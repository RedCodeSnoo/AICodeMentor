import { useState, useEffect } from 'react';
import { useParams, useNavigate } from 'react-router-dom';
import Editor from '@monaco-editor/react';
import { useUser } from '../context/UserContext';

interface Exercise {
  id: number;
  title: string;
  description: string;
  functionSignature: string;
}

interface TestResult {
  testCaseId?: number; // Point d'interrogation car parfois null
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
  // Regex pour capturer "expected: <X> but was: <Y>"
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

  // État pour le test sélectionné (pour l'affichage à droite)
  const [selectedTestIndex, setSelectedTestIndex] = useState<number>(0);

  useEffect(() => {
    if (!exerciseId) return;
    fetch(`/api/exercises/${exerciseId}`)
      .then(res => {
        if (!res.ok) throw new Error(`Erreur ${res.status}`);
        return res.json();
      })
      .then((data: Exercise) => {
        setExercise(data);
        setCode(data.functionSignature);
      })
      .catch(() => setError("Cet exercice n'a pas pu être chargé."));
  }, [exerciseId]);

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
    setSelectedTestIndex(0); // On remet la sélection sur le premier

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

      if (!response.ok) {
        throw new Error(result.feedback || `Erreur: ${response.statusText}`);
      }

      setSubmissionResult(result);

      // Si on a des résultats, on essaie de sélectionner le premier qui a échoué par défaut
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

  // --- Helpers ---

  const getStatusColor = (status: string) => {
    if (status === 'SUCCESS') return 'is-success';
    if (status === 'FAILED') return 'is-info';
    return 'is-danger';
  };

  // Générateur de contenu pour l'éditeur Monaco de droite
//   const generateTestDetails = (test: TestResult | undefined, index: number) => {
//       if (!test) return "// Sélectionnez un test pour voir les détails.";
//
//       const testLabel = test.testCaseId ? `Test #${test.testCaseId}` : `Test #${index + 1}`;
//       const statusStr = test.passed ? "SUCCÈS" : "ÉCHEC";
//
//       let content = `// === RÉSULTAT DU ${testLabel.toUpperCase()} ===\n`;
//       content += `// Statut : ${statusStr}\n\n`;
//
//       if (test.passed) {
//         content += `// ✅ Tout est correct pour ce cas de test.\n`;
//       } else {
//         content += `// ❌ Le résultat obtenu n'est pas celui attendu.\n`;
//
//         if (test.hint) {
//           content += `\n// 💡 INDICE :\n// ${test.hint}\n`;
//         }
//
//         if (test.message) {
//           content += `\n/* 🛠 DÉTAILS TECHNIQUES :\n${test.message}\n*/\n`;
//         }
//       }
//
//       // --- NOUVELLE PARTIE : Affichage du code du test ---
//       if (test.testCode) {
//           content += `\n\n// ===============================================\n`;
//           content += `// 🔍 CODE DU TEST (Visualisation autorisée)\n`;
//           content += `// ===============================================\n\n`;
//           content += test.testCode;
//       } else {
//           content += `\n\n// 🔒 Le code de ce test est masqué.`;
//       }
//       // ----------------------------------------------------
//
//       return content;
//   };

  if (error) {
    return (
      <section className="section">
        <div className="container"><div className="notification is-danger">{error}</div></div>
      </section>
    );
  }

  if (!exercise) {
    return (
      <section className="section">
        <div className="container"><p className="title is-4">Chargement...</p></div>
      </section>
    );
  }

  return (
    <section className="section">
      <div className="container">

        {/* Header */}
        <div className="level mb-5">
          <div className="level-left">
            <h1 className="title">{exercise.title}</h1>
          </div>
          <div className="level-right">
            <div className="buttons">
              <button className="button is-light" onClick={() => navigate('/')}>Retour</button>
              {currentUser && <button className="button is-danger is-light" onClick={handleLogout}>Déconnexion</button>}
            </div>
          </div>
        </div>

        <div className="content mb-5">
           <p>{exercise.description}</p>
        </div>

        {/* Éditeur Code Étudiant */}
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

        {/* --- ZONE RÉSULTATS --- */}
        {submissionResult && (
          <div className="mt-6 animate__animated animate__fadeIn">

            {/* Notification Globale */}
            <div className={`notification ${getStatusColor(submissionResult.globalStatus)}`}>
              <p className="is-size-5 has-text-weight-bold">
                {submissionResult.globalStatus === 'SUCCESS' && "Bravo ! Tous les tests passent."}
                {submissionResult.globalStatus === 'FAILED' && "Certains tests ont échoué."}
                {submissionResult.globalStatus === 'ERROR' && "Erreur d'exécution."}
              </p>
              {submissionResult.feedback && <p className="mt-2" style={{fontFamily: 'monospace'}}>{submissionResult.feedback}</p>}
            </div>

            {/* Interface Master-Detail */}
            {submissionResult.results && submissionResult.results.length > 0 && (
              <div className="columns is-variable is-4 mt-4">

                {/* COLONNE GAUCHE : Boutons de sélection */}
                <div className="column is-one-third">
                  <h3 className="title is-6 has-text-grey mb-3">LISTE DES TESTS</h3>
                  <div className="buttons">
                    {submissionResult.results.map((res, index) => {
                      // 1. Calcul des labels et états
                      const label = res.testCaseId ? `Test #${res.testCaseId}` : `Test #${index + 1}`;
                      const isSelected = selectedTestIndex === index;

                      // 2. Détermination de la couleur (Vert ou Rouge)
                      // Si c'est sélectionné : couleur vive (is-success / is-danger)
                      // Si pas sélectionné : couleur pâle (is-light)
                      let buttonClass = "button is-fullwidth is-justify-content-space-between mb-2 ";

                      if (res.passed) {
                        buttonClass += isSelected ? "is-success" : "is-success is-light";
                      } else {
                        buttonClass += isSelected ? "is-danger" : "is-danger is-light";
                      }

                      // Optionnel : Ajout d'une ombre ou bordure si sélectionné
                      if (isSelected) {
                          buttonClass += " has-text-weight-bold";
                          // On peut ajouter une petite bordure pour renforcer la sélection
                          // style={{ border: '2px solid #... '}}
                      } else {
                          buttonClass += " is-outlined"; // Optionnel, rend le bouton plus léger
                      }

                      return (
                        <button
                          key={index}
                          onClick={() => setSelectedTestIndex(index)}
                          className={buttonClass}
                        >
                          <span>{label}</span>

                          {/* Icône à droite */}
                          <span className="icon">
                            {res.passed ? (
                              <i className="fas fa-check"></i>
                            ) : (
                              <i className="fas fa-times"></i>
                            )}
                          </span>
                        </button>
                      );
                    })}
                  </div>
                </div>

                {/* COLONNE DROITE : Logique Tests Cachés Stricte */}
                <div className="column">
                  <h3 className="title is-6 has-text-grey mb-3">DÉTAILS DU RÉSULTAT</h3>

                  {(() => {
                    const test = submissionResult.results[selectedTestIndex];
                    const diff = extractExpectedActual(test.message);
                    const label = test.testCaseId ? `Test #${test.testCaseId}` : `Test #${selectedTestIndex + 1}`;

                    // Couleurs Dark Mode
                    const darkBg = '#1e1e1e';
                    const darkerBg = '#252526';
                    const borderColor = '#333';

                    // Booléen pour simplifier la lecture : Le test est-il visible ?
                    // On considère qu'il est visible si le backend nous a envoyé le code (testCode)
                    const isVisible = !!test.testCode;

                    return (
                      <div className="card" style={{ height: '100%', backgroundColor: darkBg, border: `1px solid ${borderColor}`, display: 'flex', flexDirection: 'column' }}>

                        {/* 1. EN-TÊTE */}
                        <header className="card-header" style={{ backgroundColor: darkerBg, borderBottom: `1px solid ${borderColor}` }}>
                           <div className="card-header-title is-justify-content-space-between has-text-light">
                              <span className="is-size-5">{test.testName || label}</span>
                              {test.passed ? (
                                 <span className="tag is-success is-light">Succès</span>
                              ) : (
                                 <span className="tag is-danger is-light">Échec</span>
                              )}
                           </div>
                        </header>

                        {/* 2. CORPS */}
                        <div className="card-content p-4 has-text-light" style={{ flex: 1, overflowY: 'auto' }}>

                          {/* --- CAS A : SUCCÈS --- */}
                          {test.passed && (
                            <div className="mb-5 p-4" style={{ backgroundColor: '#162818', border: '1px solid #23d160', borderRadius: '4px' }}>
                              <div className="columns is-vcentered is-mobile">
                                <div className="column is-narrow">
                                  <span className="icon is-large has-text-success">
                                    <i className="fas fa-check-circle fa-2x"></i>
                                  </span>
                                </div>
                                <div className="column">
                                  <p className="title is-5 has-text-success mb-1">Excellent !</p>
                                  <p className="subtitle is-6 has-text-light">
                                    Votre code passe ce test avec succès.
                                  </p>
                                </div>
                              </div>
                            </div>
                          )}

                          {/* --- CAS B : ÉCHEC + VISIBLE --- */}
                          {!test.passed && isVisible && (
                            <>
                                {/* Attendu / Obtenu */}
                                <div className="mb-5">
                                  {diff ? (
                                    <div className="columns is-multiline is-mobile">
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
                                    <div className="notification is-danger is-light"><strong>Erreur : </strong> {test.message}</div>
                                  )}

                                  {/* Indice */}
                                  {test.hint && (
                                    <div className="mt-3 p-3" style={{ backgroundColor: '#3a3a2a', borderLeft: '4px solid #ffe08a', borderRadius: '2px' }}>
                                      <strong className="has-text-warning">💡 Indice : </strong> <span className="has-text-light">{test.hint}</span>
                                    </div>
                                  )}
                                </div>

                                {/* Code Source */}
                                <div className="mt-4">
                                  <h6 className="title is-6 mb-2 has-text-grey">
                                    <span className="icon-text">
                                      <span className="icon"><i className="fas fa-code"></i></span>
                                      <span>Code du test qui a échoué</span>
                                    </span>
                                  </h6>
                                  <div style={{ height: '250px', border: `1px solid ${borderColor}`, borderRadius: '4px', overflow: 'hidden' }}>
                                    <Editor
                                      height="100%"
                                      language="java"
                                      theme="vs-dark"
                                      value={test.testCode}
                                      options={{
                                        readOnly: true,
                                        minimap: { enabled: false },
                                        lineNumbers: 'off',
                                        tabSize: 2,
                                        fontSize: 12,
                                        scrollBeyondLastLine: false,
                                        renderLineHighlight: 'none'
                                      }}
                                    />
                                  </div>
                                </div>
                            </>
                          )}

                          {/* --- CAS C : ÉCHEC + CACHÉ --- */}
                          {!test.passed && !isVisible && (
                             <div className="is-flex is-flex-direction-column is-align-items-center is-justify-content-center h-100 p-6 has-text-centered" style={{ border: '2px dashed #444', borderRadius: '8px', backgroundColor: '#252526', marginTop: '20px' }}>

                                <span className="icon is-large has-text-grey-light mb-4">
                                   <i className="fas fa-lock fa-3x"></i>
                                </span>

                                <h4 className="title is-5 has-text-light">Détails Masqués</h4>
                                <p className="has-text-grey-light mb-4">
                                  Ce test a échoué, mais c'est un test "Secret".<br/>
                                  Vous ne pouvez pas voir les valeurs attendues ni le code du test.
                                </p>

                                {/* On affiche quand même l'indice s'il y en a un, c'est souvent la seule aide ! */}
                                {test.hint && (
                                    <div className="p-3 mt-2 is-fullwidth" style={{ backgroundColor: '#3a3a2a', borderLeft: '4px solid #ffe08a', borderRadius: '2px', textAlign: 'left', width: '100%' }}>
                                      <strong className="has-text-warning">💡 Indice : </strong> <span className="has-text-light">{test.hint}</span>
                                    </div>
                                )}
                             </div>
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