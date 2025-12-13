import { useState, useEffect } from 'react';
import { useParams, useNavigate } from 'react-router-dom';
import Editor from '@monaco-editor/react';
import { useUser } from '../context/UserContext';

const AiRefineInput = ({ onRefine, loading }: { onRefine: (prompt: string) => void, loading: boolean }) => {
  const [input, setInput] = useState("");
  return (
    <div className="field has-addons mt-2 mb-4">
      <div className="control is-expanded">
        <input
          className="input is-small"
          type="text"
          placeholder="Ex: Reformule..."
          value={input}
          onChange={e => setInput(e.target.value)}
          onKeyDown={e => { if(e.key === 'Enter') onRefine(input); }}
        />
      </div>
      <div className="control">
        <button
          className={`button is-small is-info is-light ${loading ? 'is-loading' : ''}`}
          onClick={() => onRefine(input)}
          disabled={!input.trim() || loading}
        >
          ✨ IA
        </button>
      </div>
    </div>
  );
};

interface TestCase {
  id?: number;
  junitCode: string;
  visible: boolean;
}

interface Concept {
  id: number;
  name: string;
}

interface ExerciseData {
  id: number;
  title: string;
  description: string;
  difficulty: string;
  language: string;
  functionSignature: string;
  solutionCode: string;
  published: boolean;
  concepts: Concept[];
  testCases: TestCase[];
}

interface TestResult {
    passed: boolean;
    message: string;
}

interface VerifyResult {
    success: boolean;
    globalStatus: string;
    feedback: string;
    results: TestResult[];
}

export function ExerciseEditorPage() {
  const { exerciseId } = useParams<{ exerciseId: string }>();
  const navigate = useNavigate();
  const { logout } = useUser();

  const [exercise, setExercise] = useState<ExerciseData | null>(null);
  const [loading, setLoading] = useState(true);
  const [activeRefinements, setActiveRefinements] = useState<string[]>([]);
  const [newConcept, setNewConcept] = useState("");

  // États pour la vérification
  const [verifying, setVerifying] = useState(false);
  const [verifyResult, setVerifyResult] = useState<VerifyResult | null>(null);

  useEffect(() => {
    fetch(`/api/exercises/${exerciseId}`)
      .then(res => res.json())
      .then(data => {
        fetch(`/api/testcases/exercise/${exerciseId}`)
          .then(res => res.json())
          .then(tests => {
            const safeData = { ...data, difficulty: data.difficulty || 'L1' };
            setExercise({ ...safeData, concepts: data.concepts || [], testCases: tests });
            setLoading(false);
          });
      })
      .catch(err => console.error(err));
  }, [exerciseId]);

  const handleRefine = async (targetType: 'TITLE' | 'DESCRIPTION' | 'SIGNATURE' | 'SOLUTION' | 'TEST', instruction: string, targetId?: number) => {
      if (!exercise) return;

      const operationKey = targetId ? `${targetType}-${targetId}` : targetType;

      setActiveRefinements(prev => [...prev, operationKey]);

      let currentContent = "";
      if (targetType === 'TEST' && targetId !== undefined) {
        const test = exercise.testCases.find(tc => tc.id === targetId);
        if (test) currentContent = test.junitCode;
      } else if (targetType === 'SOLUTION') {
        currentContent = exercise.solutionCode;
      }

      try {
        const res = await fetch(`/api/exercises/${exercise.id}/refine`, {
          method: 'POST',
          headers: { 'Content-Type': 'application/json' },
          body: JSON.stringify({ targetType, targetId, instruction, currentContent })
        });
        const data = await res.json();

        if (res.ok) {
          if (targetType === 'TITLE') {
              setExercise(prev => prev ? {...prev, title: data.result} : null);
          } else if (targetType === 'DESCRIPTION') {
              setExercise(prev => prev ? {...prev, description: data.result} : null);
          } else if (targetType === 'SIGNATURE') {
              setExercise(prev => prev ? {...prev, functionSignature: data.result} : null);
          } else if (targetType === 'SOLUTION') {
              setExercise(prev => prev ? {...prev, solutionCode: data.result} : null);
          } else if (targetType === 'TEST' && targetId !== undefined) {
              setExercise(prev => {
                  if(!prev) return null;
                  const newTests = prev.testCases.map(tc =>
                      tc.id === targetId ? {...tc, junitCode: data.result} : tc
                  );
                  return {...prev, testCases: newTests};
              });
          }
        } else {
          alert("Erreur IA: " + (data.message || "Une erreur est survenue"));
        }
      } catch (err) {
        console.error(err);
        alert("Erreur de communication avec l'IA");
      } finally {
        // 3. Retirer la clé de la liste (libère le bouton)
        setActiveRefinements(prev => prev.filter(key => key !== operationKey));
      }
    };

  const handleVerify = async () => {
    if (!exercise) return;
    setVerifying(true);
    setVerifyResult(null);
    try {
        const payload = {
            solutionCode: exercise.solutionCode,
            testCodes: exercise.testCases.map(tc => tc.junitCode)
        };

        const res = await fetch(`/api/exercises/${exercise.id}/verify`, {
            method: 'POST',
            headers: {'Content-Type': 'application/json'},
            body: JSON.stringify(payload)
        });

        // Maintenant le backend renvoie toujours un JSON valide, même en cas d'erreur de compil
        const result = await res.json();
        setVerifyResult(result);

    } catch (e: any) {
        setVerifyResult({
            success: false,
            globalStatus: 'ERROR',
            feedback: "Erreur technique : " + e.message,
            results: []
        });
    }
    finally { setVerifying(false); }
  };

  const handleAddConcept = () => {
    if (!newConcept.trim() || !exercise) return;
    setExercise({ ...exercise, concepts: [...exercise.concepts, { id: -Date.now(), name: newConcept.trim() }] });
    setNewConcept("");
  };

  const handleRemoveConcept = (index: number) => {
    if (!exercise) return;
    const newConcepts = [...exercise.concepts];
    newConcepts.splice(index, 1);
    setExercise({ ...exercise, concepts: newConcepts });
  };

  const handleSave = async (publish: boolean) => {
    if (!exercise) return;
    const dto = {
      title: exercise.title,
      description: exercise.description,
      difficulty: exercise.difficulty,
      language: exercise.language,
      functionSignature: exercise.functionSignature,
      solutionCode: exercise.solutionCode,
      published: publish,
      concepts: exercise.concepts.map(c => c.name),
      testCases: exercise.testCases
    };

    const res = await fetch(`/api/exercises/${exercise.id}`, {
      method: 'PUT',
      headers: { 'Content-Type': 'application/json' },
      body: JSON.stringify(dto)
    });
    if (res.ok) navigate('/');
    else alert("Erreur lors de la sauvegarde");
  };

  const handleDelete = async () => {
    if(!confirm("Supprimer définitivement cet exercice ?")) return;
    try {
        await fetch(`/api/exercises/${exerciseId}`, { method: 'DELETE' });
        navigate('/');
    } catch (err) { alert("Erreur suppression"); }
  };

  const handleLogout = () => {
    logout();
    navigate('/login');
  };

  if (loading || !exercise) return <div>Chargement...</div>;

  return (
    <section className="section">
      <div className="container">
        <div className="level mb-5">
          <div className="level-left">
            <div>
              <h1 className="title">{exercise.published ? "Éditer l'exercice" : "Validation (Brouillon)"}</h1>
              <button className="button is-small is-ghost pl-0" onClick={() => navigate('/')}>&larr; Retour au tableau de bord</button>
            </div>
          </div>
          <div className="level-right">
             <button className="button is-small is-danger is-light" onClick={handleLogout}>Déconnexion</button>
          </div>
        </div>

        <div className="columns">
            <div className="column">
                <div className="field">
                  <label className="label">Titre</label>
                  <input className="input" value={exercise.title} onChange={e => setExercise({...exercise, title: e.target.value})} />
                   <AiRefineInput
                       loading={activeRefinements.includes('TITLE')}
                       onRefine={(txt) => handleRefine('TITLE', txt)}
                   />
                </div>
            </div>
            <div className="column is-narrow">
                <div className="field">
                  <label className="label">Niveau</label>
                  <div className="control">
                    <div className="select">
                      <select
                        value={exercise.difficulty}
                        onChange={(e) => setExercise({ ...exercise, difficulty: e.target.value })}
                      >
                        <option value="L1">L1</option>
                        <option value="L2">L2</option>
                        <option value="L3">L3</option>
                        <option value="M1">M1</option>
                        <option value="M2">M2</option>
                      </select>
                    </div>
                  </div>
                </div>
            </div>
        </div>

        <div className="field">
          <label className="label">Concepts</label>
          <div className="box" style={{ padding: '1rem' }}>
            <div className="tags are-medium mb-3">
              {exercise.concepts.map((c, idx) => (
                  <span key={c.id || idx} className="tag is-info is-light">
                    {c.name}
                    <button className="delete is-small" onClick={() => handleRemoveConcept(idx)}></button>
                  </span>
                ))}
            </div>
            <div className="field has-addons">
              <div className="control">
                <input
                  className="input is-small"
                  type="text"
                  placeholder="Nouveau concept..."
                  value={newConcept}
                  onChange={e => setNewConcept(e.target.value)}
                  onKeyDown={e => { if(e.key === 'Enter') handleAddConcept(); }}
                />
              </div>
              <div className="control">
                <button className="button is-small is-success" onClick={handleAddConcept}>+</button>
              </div>
            </div>
          </div>
        </div>

        <div className="field">
          <label className="label">Énoncé</label>
          <textarea className="textarea" value={exercise.description} rows={4} onChange={e => setExercise({...exercise, description: e.target.value})} />
          <AiRefineInput
              loading={activeRefinements.includes('DESCRIPTION')}
              onRefine={(txt) => handleRefine('DESCRIPTION', txt)}
          />
        </div>

        <div className="columns">
          <div className="column">
            <label className="label">Squelette (Signature)</label>
            <Editor height="200px" language="java" theme="vs-dark" value={exercise.functionSignature} onChange={v => setExercise({...exercise, functionSignature: v || ''})} options={{tabSize: 2, insertSpaces: true, detectIndentation: false, }} />
            <AiRefineInput
                loading={activeRefinements.includes('SIGNATURE')}
                onRefine={(txt) => handleRefine('SIGNATURE', txt)}
            />
          </div>
          <div className="column">
            <div className="level mb-2">
                <div className="level-left"><label className="label mb-0">Solution (Référence)</label></div>
                <div className="level-right">
                    <button
                        className={`button is-small ${verifying ? 'is-loading' : 'is-primary'}`}
                        onClick={handleVerify}
                    >
                        <span className="icon"><i className="fas fa-play"></i></span>
                        <span>Vérifier la Solution</span>
                    </button>
                </div>
            </div>

            {/* --- AFFICHAGE SIMPLIFIÉ DU RÉSULTAT --- */}
            {verifyResult && (
                <article className={`message is-small mb-3 ${verifyResult.success ? 'is-success' : 'is-danger'}`}>
                  <div className="message-header">
                    <p>
                        {verifyResult.success
                            ? "✅ Code valide : Tous les tests passent."
                            : "❌ Vérification échouée"}
                    </p>
                    <button className="delete" aria-label="delete" onClick={() => setVerifyResult(null)}></button>
                  </div>

                  <div className="message-body">
                    {/* Erreur de compilation ou système */}
                    {!verifyResult.success && verifyResult.results.length === 0 && (
                        <div>
                            <strong>Erreur de compilation :</strong>
                            <pre className="mt-2 has-background-white-ter has-text-danger p-2" style={{whiteSpace: 'pre-wrap'}}>
                                {verifyResult.feedback || "Erreur inconnue"}
                            </pre>
                        </div>
                    )}

                    {/* Liste simple des tests échoués */}
                    {!verifyResult.success && verifyResult.results.length > 0 && (
                        <div>
                            <strong>Tests échoués :</strong>
                            <ul className="mt-2 ml-4" style={{listStyleType: 'disc'}}>
                                {verifyResult.results.map((res, i) => (
                                    <li key={i} className={res.passed ? "has-text-success" : "has-text-danger has-text-weight-bold"}>
                                        Test #{i+1} : {res.passed ? "OK" : "ÉCHEC"}
                                        {!res.passed && (
                                            <span className="is-size-7 has-text-grey ml-2">
                                                ({res.message})
                                            </span>
                                        )}
                                    </li>
                                ))}
                            </ul>
                        </div>
                    )}
                  </div>
                </article>
            )}

            <Editor height="200px" language="java" theme="vs-dark" value={exercise.solutionCode} onChange={v => setExercise({...exercise, solutionCode: v || ''})} options={{tabSize: 2, insertSpaces: true, detectIndentation: false, }} />
            <AiRefineInput
                loading={activeRefinements.includes('SOLUTION')}
                onRefine={(txt) => handleRefine('SOLUTION', txt)}
            />
          </div>
        </div>

        <h3 className="title is-5 mt-5">Tests Unitaires (JUnit 5)</h3>
        {exercise.testCases.map((tc, idx) => (
          <div key={idx} className="box" style={{borderLeft: tc.visible ? '5px solid #48c774' : '5px solid #ccc'}}>
             <div className="level">
                <div className="level-left">
                    <span className="tag is-light is-medium">Test #{idx + 1}</span>
                </div>
                <div className="level-right">
                    <label className="checkbox mr-4">
                        <input type="checkbox" checked={tc.visible} onChange={e => {
                           const newTests = exercise.testCases.map((t, i) => i === idx ? {...t, visible: e.target.checked} : t);
                           setExercise({...exercise, testCases: newTests});
                        }} /> Visible par l'étudiant
                    </label>
                    <button className="delete" onClick={() => {
                        const newTests = exercise.testCases.filter((_, i) => i !== idx);
                        setExercise({...exercise, testCases: newTests});
                    }}></button>
                </div>
             </div>
             <Editor
                height="120px"
                language="java"
                theme="vs-dark"
                value={tc.junitCode}
                options={{ minimap: { enabled: false }, lineNumbers: 'off', tabSize: 2, insertSpaces: true, detectIndentation: false, }}
                onChange={v => {
                  const newTests = exercise.testCases.map((t, i) => i === idx ? {...t, junitCode: v || ''} : t);
                  setExercise({...exercise, testCases: newTests});
                }}
             />
             {tc.id && (
               <AiRefineInput
                    loading={activeRefinements.includes(`TEST-${tc.id}`)} // Clé unique par test
                    onRefine={(txt) => handleRefine('TEST', txt, tc.id)}
                 />
             )}
          </div>
        ))}

        <button className="button is-small is-info mb-5" onClick={() => {
          setExercise({
            ...exercise,
            testCases: [...exercise.testCases, {
                id: -Date.now(),
                junitCode: "@Test\nvoid testNew() {\n  //...\n}",
                visible: false
            }]
          });
        }}>+ Ajouter un test</button>

        <div className="buttons is-right">
          <button className="button is-danger is-light" onClick={handleDelete}>Supprimer / Annuler</button>
          <button className="button is-light" onClick={() => handleSave(false)}>Sauvegarder Brouillon</button>
          <button className="button is-primary" onClick={() => handleSave(true)}>{exercise.published ? "Mettre à jour" : "Valider et Publier"}</button>
        </div>
      </div>
    </section>
  );
}