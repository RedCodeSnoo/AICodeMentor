import { useState, useEffect } from 'react';
import { useParams, useNavigate } from 'react-router-dom';
import Editor from '@monaco-editor/react';
import { useUser } from '../context/UserContext';

interface Exercise {
  id: number;
  title: string;
  description: string;
  functionSignature: string;
  concepts?: { id: number, name: string }[];
}

interface TestResult {
  testCaseId?: number;
  testName?: string;
  passed: boolean;
  message: string;
  hint: string;
  testCode?: string;
}

interface SubmissionResult {
  globalStatus: string;
  feedback: string;
  results: TestResult[];
}

const extractExpectedActual = (message: string) => {
  if (!message) return null;
  const regex = /expected: <(.*?)> but was: <(.*?)>/;
  const match = message.match(regex);
  if (match) {
    return { expected: match[1], actual: match[2] };
  }
  return null;
};

export function ExercisePage() {
  const { exerciseId } = useParams<{ exerciseId: string }>();
  const { currentUser, logout } = useUser();
  const navigate = useNavigate();

  const [exercise, setExercise] = useState<Exercise | null>(null);
  const [error, setError] = useState<string | null>(null);
  const [code, setCode] = useState<string>("");

  const [isSubmitting, setIsSubmitting] = useState(false);
  const [submissionResult, setSubmissionResult] = useState<SubmissionResult | null>(null);

  const [selectedTestIndex, setSelectedTestIndex] = useState<number>(0);

  // Stockage des indices IA par index de test
  const [testHints, setTestHints] = useState<{ [key: number]: string }>({});
  const [loadingHintIndex, setLoadingHintIndex] = useState<number | null>(null);

  useEffect(() => {
    if (!exerciseId) return;

    // 1. On charge l'exercice
    fetch(`/api/exercises/${exerciseId}`)
      .then(res => {
        if (!res.ok) throw new Error(`Erreur ${res.status}`);
        return res.json();
      })
      .then((data: Exercise) => {
        setExercise(data);

        // 2. Si l'utilisateur est connecté, on cherche sa dernière réponse
        if (currentUser) {
            fetch(`/api/answers/last/user/${currentUser.id}/exercise/${exerciseId}`)
                .then(res => {
                    if (res.ok) return res.json();
                    return null; // Pas de réponse trouvée (404)
                })
                .then(answer => {
                    if (answer && answer.code) {
                        // On a trouvé une ancienne réponse -> on la remet
                        setCode(answer.code);
                    } else {
                        // Pas de réponse -> on met le squelette par défaut
                        setCode(data.functionSignature);
                    }
                })
                .catch(() => {
                    // En cas d'erreur technique, on met le squelette par défaut
                    setCode(data.functionSignature);
                });
        } else {
            setCode(data.functionSignature);
        }
      })
      .catch(() => setError("Cet exercice n'a pas pu être chargé."));
  }, [exerciseId, currentUser]);

  function handleEditorChange(value: string | undefined) {
    setCode(value || "");
  }

  function handleLogout() {
    logout();
    navigate('/login');
  }

  async function handleSubmit() {
    if (!exerciseId || !currentUser) {
      setError("Vous devez être connecté pour soumettre.");
      return;
    }

    setIsSubmitting(true);
    setSubmissionResult(null);
    setTestHints({});
    setSelectedTestIndex(0);

    const createAnswerDTO = {
      code: code,
      status: "PENDING",
      feedback: "",
      answeredById: currentUser.id,
      exerciseId: parseInt(exerciseId),
    };

    try {
      const response = await fetch('/api/answers', {
        method: 'POST',
        headers: { 'Content-Type': 'application/json' },
        body: JSON.stringify(createAnswerDTO),
      });

      const result: SubmissionResult = await response.json();

      if (!response.ok) throw new Error(result.feedback || `Erreur: ${response.statusText}`);

      setSubmissionResult(result);

      if (result.results && result.results.length > 0) {
        const firstFailedIndex = result.results.findIndex(r => !r.passed);
        setSelectedTestIndex(firstFailedIndex >= 0 ? firstFailedIndex : 0);
      }

    } catch (err) {
      if (err instanceof Error) {
        setSubmissionResult({
          globalStatus: "ERROR",
          feedback: err.message,
          results: []
        });
      }
    } finally {
      setIsSubmitting(false);
    }
  }

  // Demander un indice (empêche la propagation du clic pour ne pas changer la sélection si on clique juste sur l'ampoule)
  async function handleAskAI(e: React.MouseEvent, index: number) {
    e.stopPropagation(); // Important : ne pas déclencher le clic du bouton parent

    if (!exerciseId || !code || !submissionResult) return;

    // Si on a déjà un indice, ne rien faire (ou on pourrait imaginer un refresh)
    if (testHints[index]) return;

    setLoadingHintIndex(index);
    // On sélectionne quand même le test pour voir le résultat apparaître à droite
    setSelectedTestIndex(index);

    const test = submissionResult.results[index];

    const payload = {
        studentCode: code,
        failingTestCode: test.testCode || "Code masqué",
        errorMessage: test.message || "Erreur"
    };

    try {
      const response = await fetch(`/api/exercises/${exerciseId}/hint`, {
        method: 'POST',
        headers: { 'Content-Type': 'application/json' },
        body: JSON.stringify(payload),
      });

      if (!response.ok) throw new Error("Erreur");
      const hintText = await response.text();

      setTestHints(prev => ({ ...prev, [index]: hintText }));

    } catch (e) {
      setTestHints(prev => ({ ...prev, [index]: "Indisponible." }));
    } finally {
      setLoadingHintIndex(null);
    }
  }

  const getStatusColor = (status: string) => {
    if (status === 'SUCCESS') return 'is-success';
    if (status === 'FAILED') return 'is-info';
    return 'is-danger';
  };

  if (error) return <div className="notification is-danger m-5">{error}</div>;
  if (!exercise) return <div className="section"><p className="title">Chargement...</p></div>;

  return (
    <section className="section">
      <div className="container">

        {/* Header */}
        <div className="level mb-5">
          <div className="level-left">
            <div className="level-item">
                <div>
                  <h1 className="title">{exercise.title}</h1>
                </div>
            </div>
          </div>
          <div className="level-right">
            <div className="buttons">
              <button className="button is-light" onClick={() => navigate('/')}>Retour</button>
              {currentUser && <button className="button is-danger is-light" onClick={handleLogout}>Déconnexion</button>}
            </div>
          </div>
        </div>

        {/* Tags des concepts */}
        <div className="tags mb-5">
          {exercise.concepts && exercise.concepts.map(c => (
            <span key={c.id} className="tag is-info is-light is-rounded">
              #{c.name}
            </span>
          ))}
        </div>

        {/* Informations utilisateur */}
        {currentUser && (
          <div className="notification is-info is-light mb-4">
            <strong>Connecté en tant que :</strong> {currentUser.email}
            <span className={`tag ml-2 ${currentUser.role === 'TEACHER' ? 'is-info' : 'is-success'}`}>
              {currentUser.role === 'TEACHER' ? 'Enseignant' : 'Étudiant'}
            </span>
          </div>
        )}

        {/* Éditeur */}
        <h2 className="subtitle is-4">Votre Solution</h2>
        <div className="box p-0 mb-5" style={{ border: '1px solid #dbdbdb' }}>
          <Editor
            height="40vh"
            language="java"
            theme="vs-dark"
            value={code}
            onChange={handleEditorChange}
            options={{ minimap: { enabled: false }, tabSize: 2, }}
          />
        </div>

        <button
          className={`button is-primary is-medium ${isSubmitting ? 'is-loading' : ''}`}
          onClick={handleSubmit}
          disabled={isSubmitting}
        >
          <span>Soumettre la solution</span>
        </button>

        {/* --- RÉSULTATS --- */}
        {submissionResult && (
          <div className="mt-6 animate__animated animate__fadeIn">

            {/* Notification Globale */}
            <div className={`notification ${getStatusColor(submissionResult.globalStatus)}`}>
              <p className="is-size-5 has-text-weight-bold">
                {submissionResult.globalStatus === 'SUCCESS' ? "Bravo ! Tous les tests passent." : "Certains tests ont échoué."}
              </p>
              {submissionResult.feedback && <p className="mt-2" style={{fontFamily: 'monospace'}}>{submissionResult.feedback}</p>}
            </div>

            {/* Interface Master-Detail */}
            {submissionResult.results && submissionResult.results.length > 0 && (
              <div className="columns is-variable is-4 mt-4">

                {/* COLONNE GAUCHE : LISTE DES TESTS (CORRIGÉE VISUELLEMENT) */}
                                <div className="column is-one-third">
                                  <h3 className="title is-6 has-text-grey mb-3">LISTE DES TESTS</h3>

                                  <div>
                                    {submissionResult.results.map((res, index) => {
                                      const label = res.testCaseId ? `Test #${res.testCaseId}` : `Test #${index + 1}`;
                                      const isSelected = selectedTestIndex === index;
                                      const isLoadingThis = loadingHintIndex === index;
                                      const hasHint = !!testHints[index];

                                      // Couleur du bouton principal (Nom du test)
                                      let buttonClass = "button is-fullwidth is-justify-content-space-between ";
                                      if (res.passed) {
                                        buttonClass += isSelected ? "is-success" : "is-success is-light";
                                      } else {
                                        buttonClass += isSelected ? "is-danger" : "is-danger is-light";
                                      }
                                      if (isSelected) buttonClass += " has-text-weight-bold";

                                      return (
                                        <div key={index} style={{ display: 'flex', marginBottom: '0.75rem', gap: '0.5rem' }}>

                                            {/* 1. Gros bouton (Nom du test) */}
                                            <button
                                                onClick={() => setSelectedTestIndex(index)}
                                                className={buttonClass}
                                                style={{ flex: 1, minWidth: 0 }}
                                            >
                                              <span style={{ textOverflow: 'ellipsis', overflow: 'hidden', whiteSpace: 'nowrap' }}>{label}</span>
                                              <span className="icon">
                                                {res.passed ? <i className="fas fa-check"></i> : <i className="fas fa-times"></i>}
                                              </span>
                                            </button>

                                            {/* 2. Bouton Indice (CORRECTION COULEUR ICI) */}
                                            {!res.passed && (
                                                <button
                                                    // MODIFICATION ICI : 'is-info is-outlined' au lieu de 'is-white'
                                                    className={`button ${hasHint ? 'is-warning' : 'is-info is-outlined'} ${isLoadingThis ? 'is-loading' : ''}`}
                                                    onClick={(e) => handleAskAI(e, index)}
                                                    title="Obtenir de l'aide sur ce test"
                                                    style={{
                                                      flex: '0 0 auto',
                                                      borderColor: hasHint ? '#ffe08a' : '#209cee', // Bordure bleue si pas d'indice
                                                      paddingLeft: '0.75em',
                                                      paddingRight: '0.75em'
                                                    }}
                                                >
                                                    <span className="icon is-small">
                                                        <i className="fas fa-lightbulb"></i>
                                                    </span>
                                                    <span className="is-size-7 ml-1 has-text-weight-semibold">
                                                        {hasHint ? "Voir l'indice" : "Demander un indice"}
                                                    </span>
                                                </button>
                                            )}
                                        </div>
                                      );
                                    })}
                                  </div>
                                </div>

                {/* COLONNE DROITE : DÉTAILS + AFFICHAGE DE L'INDICE */}
                <div className="column">
                  <h3 className="title is-6 has-text-grey mb-3">DÉTAILS DU RÉSULTAT</h3>

                  {(() => {
                    const test = submissionResult.results[selectedTestIndex];
                    const diff = extractExpectedActual(test.message);
                    const label = test.testCaseId ? `Test #${test.testCaseId}` : `Test #${selectedTestIndex + 1}`;
                    const currentAiHint = testHints[selectedTestIndex]; // L'indice récupéré
                    const isVisible = !!test.testCode;

                    // Thème Dark
                    const darkBg = '#1e1e1e';
                    const darkerBg = '#252526';
                    const borderColor = '#333';

                    return (
                      <div className="card" style={{ height: '100%', backgroundColor: darkBg, border: `1px solid ${borderColor}`, display: 'flex', flexDirection: 'column' }}>

                        {/* EN-TÊTE */}
                        <header className="card-header" style={{ backgroundColor: darkerBg, borderBottom: `1px solid ${borderColor}` }}>
                           <div className="card-header-title is-justify-content-space-between has-text-light">
                              <span className="is-size-5">{test.testName || label}</span>
                              {test.passed ? <span className="tag is-success is-light">Succès</span> : <span className="tag is-danger is-light">Échec</span>}
                           </div>
                        </header>

                        {/* CORPS */}
                        <div className="card-content p-4 has-text-light" style={{ flex: 1, overflowY: 'auto' }}>

                          {/* SUCCÈS */}
                          {test.passed && (
                            <div className="mb-5 p-4" style={{ backgroundColor: '#162818', border: '1px solid #23d160', borderRadius: '4px' }}>
                               <div className="columns is-vcentered is-mobile">
                                 <div className="column is-narrow"><span className="icon is-large has-text-success"><i className="fas fa-check-circle fa-2x"></i></span></div>
                                 <div className="column"><p className="title is-5 has-text-success mb-1">Excellent !</p><p className="subtitle is-6 has-text-light">Test validé.</p></div>
                               </div>
                            </div>
                          )}

                          {/* ÉCHEC */}
                          {!test.passed && (
                            <>
                                {/* INDICE IA (S'affiche ici si disponible) */}
                                {currentAiHint && (
                                    <div className="notification is-warning is-light mb-5 animate__animated animate__fadeIn">
                                        <div className="media">
                                            <div className="media-left"><span className="icon is-large"><i className="fas fa-magic fa-2x"></i></span></div>
                                            <div className="media-content">
                                                <p><strong>Conseil de l'IA :</strong></p>
                                                <p>{currentAiHint}</p>
                                            </div>
                                        </div>
                                    </div>
                                )}

                                {/* Message d'erreur / Diff */}
                                {isVisible && diff ? (
                                    <div className="columns is-multiline is-mobile mb-4">
                                      <div className="column is-6">
                                        <div style={{ border: '1px solid #23d160', borderRadius: '4px', overflow: 'hidden' }}>
                                          <div className="has-background-success has-text-white p-1 pl-2 is-size-7 has-text-weight-bold">ATTENDU</div>
                                          <div className="p-2" style={{ backgroundColor: '#2d2d2d', fontFamily: 'monospace', color: '#eee' }}>{diff.expected}</div>
                                        </div>
                                      </div>
                                      <div className="column is-6">
                                        <div style={{ border: '1px solid #f14668', borderRadius: '4px', overflow: 'hidden' }}>
                                          <div className="has-background-danger has-text-white p-1 pl-2 is-size-7 has-text-weight-bold">OBTENU</div>
                                          <div className="p-2" style={{ backgroundColor: '#2d2d2d', fontFamily: 'monospace', color: '#eee' }}>{diff.actual}</div>
                                        </div>
                                      </div>
                                    </div>
                                ) : (
                                    <div className="notification is-danger is-light mb-4"><strong>Erreur : </strong> {test.message}</div>
                                )}

                                {/* Indice Statique (BDD) */}
                                {test.hint && (
                                    <div className="mt-3 p-3" style={{ backgroundColor: '#3a3a2a', borderLeft: '4px solid #ffe08a', borderRadius: '2px' }}>
                                      <strong className="has-text-warning">💡 Indice : </strong> <span className="has-text-light">{test.hint}</span>
                                    </div>
                                )}

                                {/* Code Source */}
                                {isVisible ? (
                                    <div className="mt-5">
                                      <h6 className="title is-6 mb-2 has-text-grey">Code du test</h6>
                                      <div style={{ height: '200px', border: `1px solid ${borderColor}`, borderRadius: '4px', overflow: 'hidden' }}>
                                        <Editor
                                          height="100%"
                                          language="java"
                                          theme="vs-dark"
                                          value={test.testCode}
                                          options={{ readOnly: true, minimap: { enabled: false }, lineNumbers: 'off', tabSize: 2, fontSize: 12, scrollBeyondLastLine: false, renderLineHighlight: 'none' }}
                                        />
                                      </div>
                                    </div>
                                ) : (
                                     <div className="p-3 mt-4 has-text-grey is-italic is-size-7" style={{ backgroundColor: '#2d2d2d', borderRadius: '4px', border: '1px dashed #444' }}>
                                       <span className="icon mr-1">🔒</span> Code du test masqué.
                                     </div>
                                )}
                            </>
                          )}
                        </div>
                      </div>
                    );
                  })()}
                </div>

              </div>
            )}
          </div>
        )}

      </div>
    </section>
  );
}