import { useState, useEffect } from 'react';
import { useParams, useNavigate } from 'react-router-dom';
import Editor from '@monaco-editor/react';
import { useUser } from '../context/UserContext';

// --- TYPES ---
interface TestCase {
  id?: number;
  junitCode: string;
  visible: boolean;
  orderIndex?: number;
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

const getDefaultTestCode = (language: string) => {
  switch (language) {
    case 'PYTHON':
      return 'def test_new():\n    assert_eq(1, 1)';
    case 'JAVASCRIPT':
      return 'function testNew() {\n    assert.deepStrictEqual(1, 1);\n}';
    case 'C':
      return 'void test_new() {\n    assert_eq(1, 1);\n}';
    default: // JAVA par défaut
      return '@Test\nvoid testNew() {\n    assertEquals(1, 1);\n}';
  }
};

const GlobalRefineBar = ({
    onRefine,
    loading,
    testCases
}: {
    onRefine: (target: string, prompt: string, testId?: number) => void,
    loading: boolean,
    testCases: TestCase[]
}) => {
  const [target, setTarget] = useState("DESCRIPTION");
  const [selectedTestId, setSelectedTestId] = useState<string>("");
  const [input, setInput] = useState("");

  useEffect(() => {
    if ((target === 'TEST') && testCases.length > 0 && !selectedTestId) {
        setSelectedTestId(testCases[0].id?.toString() || "");
    }
  }, [target, testCases, selectedTestId]);

  const handleGo = () => {
      if (target !== 'REGENERATE_TESTS' && !input.trim()) return;

      const tId = (target === 'TEST' && selectedTestId) ? parseInt(selectedTestId) : undefined;
      onRefine(target, input, tId);
      setInput("");
  };

  return (
    <div className="box has-background-info-light mb-5" style={{ borderLeft: '5px solid #3298dc' }}>
        <div className="columns is-vcentered">
            <div className="column is-narrow">
                <label className="label mb-0 has-text-info-dark">🤖 Assistant IA :</label>
            </div>

            <div className="column is-narrow">
                <div className="select">
                    <select value={target} onChange={e => setTarget(e.target.value)}>
                        <option value="TITLE">Modifier le Titre</option>
                        <option value="DESCRIPTION">Modifier l'Énoncé</option>
                        <option value="SIGNATURE">Modifier la Signature</option>
                        <option value="SOLUTION">Modifier la Solution</option>
                        <option value="TEST">Modifier un Test existant</option>
                        <option value="ADD_TEST">✨ Créer un nouveau Test</option>
                        <option value="REGENERATE_TESTS">♻️ Régénérer TOUS les tests</option>
                    </select>
                </div>
            </div>

            {target === 'TEST' && (
                <div className="column is-narrow animate__animated animate__fadeInLeft">
                    <div className="select">
                        <select value={selectedTestId} onChange={e => setSelectedTestId(e.target.value)}>
                            {testCases.map((tc, idx) => (
                                <option key={tc.id || idx} value={tc.id}>
                                    Test #{idx + 1}
                                </option>
                            ))}
                        </select>
                    </div>
                </div>
            )}

            <div className="column">
                <input
                  className="input"
                  type="text"
                  placeholder={target === 'REGENERATE_TESTS' ? "Ex: (Optionnel) Rends les tests plus stricts..." : (target === 'ADD_TEST' ? "Ex: Ajoute un test qui vérifie les valeurs nulles..." : "Ex: Simplifie, corrige, rend plus difficile...")}
                  value={input}
                  onChange={e => setInput(e.target.value)}
                  onKeyDown={e => { if(e.key === 'Enter') handleGo(); }}
                  disabled={loading}
                />
            </div>

            <div className="column is-narrow">
                <button
                  className={`button is-info ${loading ? 'is-loading' : ''}`}
                  onClick={handleGo}
                  disabled={(target !== 'REGENERATE_TESTS' && !input.trim()) || loading}
                >
                  <span className="icon"><i className="fas fa-magic"></i></span>
                  <span>Générer</span>
                </button>
            </div>
        </div>
    </div>
  );
};

export function ExerciseEditorPage() {
  const { exerciseId } = useParams<{ exerciseId: string }>();
  const navigate = useNavigate();
  const { logout } = useUser();

  const [exercise, setExercise] = useState<ExerciseData | null>(null);
  const [loading, setLoading] = useState(true);
  const [isRefining, setIsRefining] = useState(false);
  const [newConcept, setNewConcept] = useState("");
  const [verifying, setVerifying] = useState(false);
  const [verifyResult, setVerifyResult] = useState<VerifyResult | null>(null);

  useEffect(() => {
    fetch(`/api/exercises/${exerciseId}`)
      .then(res => res.json())
      .then(data => {
        fetch(`/api/testcases/exercise/${exerciseId}`)
          .then(res => res.json())
          .then(tests => {
            const sortedTests = (tests as TestCase[]).sort((a, b) => (a.orderIndex || 0) - (b.orderIndex || 0));
            const safeData = { ...data, difficulty: data.difficulty || 'L1' };
            setExercise({ ...safeData, concepts: data.concepts || [], testCases: sortedTests });
            setLoading(false);
          });
      })
      .catch(err => console.error(err));
  }, [exerciseId]);

  const handleGlobalRefine = async (targetType: string, instruction: string, targetId?: number) => {
      if (!exercise) return;
      setIsRefining(true);

      let currentContent = "";
      if (targetType === 'TEST' && targetId !== undefined) {
        const test = exercise.testCases.find(tc => tc.id === targetId);
        if (test) currentContent = test.junitCode;
      }
      if (targetType === 'TITLE') currentContent = exercise.title;
      if (targetType === 'DESCRIPTION') currentContent = exercise.description;
      if (targetType === 'SIGNATURE') currentContent = exercise.functionSignature;
      if (targetType === 'SOLUTION') currentContent = exercise.solutionCode;

      try {
        const res = await fetch(`/api/exercises/${exercise.id}/refine`, {
          method: 'POST',
          headers: { 'Content-Type': 'application/json' },
          body: JSON.stringify({
              targetType,
              targetId,
              instruction,
              currentContent,
              contextSolution: exercise.solutionCode,
              contextSignature: exercise.functionSignature,
              contextDescription: exercise.description
          })
        });
        const data = await res.json();

        if (res.ok) {
          setExercise(prev => {
              if (!prev) return null;

              if (data.type === 'TEST_LIST') {
                  const newTests: TestCase[] = (data.tests as string[]).map((code, idx) => ({
                      id: -Date.now() - idx,
                      junitCode: code,
                      visible: true,
                      orderIndex: idx + 1
                  }));
                  return { ...prev, testCases: newTests };
              }

              if (targetType === 'TITLE') return {...prev, title: data.result};
              if (targetType === 'DESCRIPTION') return {...prev, description: data.result};
              if (targetType === 'SIGNATURE') return {...prev, functionSignature: data.result};
              if (targetType === 'SOLUTION') return {...prev, solutionCode: data.result};

              if (targetType === 'TEST' && targetId !== undefined) {
                  return {
                      ...prev,
                      testCases: prev.testCases.map(tc => tc.id === targetId ? {...tc, junitCode: data.result} : tc)
                  };
              }

              if (targetType === 'ADD_TEST') {
                  const newTest: TestCase = {
                      id: -Date.now(),
                      junitCode: data.result,
                      visible: true,
                      orderIndex: prev.testCases.length + 1
                  };
                  return {...prev, testCases: [...prev.testCases, newTest]};
              }
              return prev;
          });

        } else {
          alert("Erreur IA: " + (data.message || "Une erreur est survenue"));
        }
      } catch (err) {
        console.error(err);
        alert("Erreur de communication avec l'IA");
      } finally {
        setIsRefining(false);
      }
  };

    const handleVerify = async (): Promise<boolean> => {
        if (!exercise) return false;
        setVerifying(true);
        setVerifyResult(null);
        try {
            const payload = {
                solutionCode: exercise.solutionCode,
                testCodes: exercise.testCases.map((tc) => tc.junitCode),
            };
            const res = await fetch(`/api/exercises/${exercise.id}/verify`, {
                method: "POST",
                headers: { "Content-Type": "application/json" },
                body: JSON.stringify(payload),
            });
            const result: VerifyResult = await res.json();
            setVerifyResult(result);
            return result.success;
        } catch (e: any) {
            alert("Erreur technique lors de la vérification: " + e.message);
            return false;
        } finally {
            setVerifying(false);
        }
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

    if (publish) {
      const isOk = await handleVerify();
      if (!isOk) {
        alert("❌ Publication impossible : La solution doit passer tous les tests avant d'être publiée.");
        return;
      }
    }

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

    try {
        const res = await fetch(`/api/exercises/${exercise.id}`, {
            method: 'PUT',
            headers: { 'Content-Type': 'application/json' },
            body: JSON.stringify(dto)
        });
        if (res.ok) {
            navigate("/");
        } else {
            alert("Erreur lors de la sauvegarde sur le serveur.");
        }
    } catch (err) {
        console.error(err);
        alert("Erreur de communication avec le serveur.");
    }
  };

  const handleDelete = async () => {
    if(!confirm("Supprimer définitivement cet exercice ?")) return;
    try {
        await fetch(`/api/exercises/${exerciseId}`, { method: 'DELETE' });
        navigate('/');
    } catch (err) { alert("Erreur suppression"); }
  };

  const handleLogout = () => { logout(); navigate('/login'); };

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

        <GlobalRefineBar
            loading={isRefining}
            onRefine={handleGlobalRefine}
            testCases={exercise.testCases}
        />

        <div className="columns">
            <div className="column">
                <div className="field">
                  <label className="label">Titre ({exercise.language})</label>
                  <input className="input" value={exercise.title} onChange={e => setExercise({...exercise!, title: e.target.value})} />
                </div>
            </div>
            <div className="column is-narrow">
                <div className="field">
                  <label className="label">Niveau</label>
                  <div className="control">
                    <div className="select">
                      <select
                        value={exercise.difficulty}
                        onChange={(e) => setExercise({ ...exercise!, difficulty: e.target.value })}
                      >
                        <option value="L1">L1 (Débutant)</option>
                        <option value="L2">L2 (Intermédiaire)</option>
                        <option value="L3">L3 (Avancé)</option>
                        <option value="M1">M1 (Expert)</option>
                        <option value="M2">M2 (Maître)</option>
                      </select>
                    </div>
                  </div>
                </div>
            </div>
        </div>

        <div className="field">
          <label className="label">Concepts</label>
          <div className="box" style={{ padding: '0.75rem' }}>
            <div className="tags are-medium mb-2">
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
                  placeholder="Ajouter concept..."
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
          <textarea className="textarea" value={exercise.description} rows={4} onChange={e => setExercise({...exercise!, description: e.target.value})} />
        </div>

        <div className="columns">
          {/* SIGNATURE */}
          <div className="column">
            <label className="label">Signature (Squelette)</label>
            <div style={{border: '1px solid #dbdbdb'}}>
                <Editor
                    height="200px"
                    language={exercise.language.toLowerCase()}
                    theme="vs-dark"
                    value={exercise.functionSignature}
                    onChange={v => setExercise({...exercise!, functionSignature: v || ''})}
                    options={{tabSize: 2, minimap: {enabled: false}}}
                />
            </div>
          </div>

          {/* SOLUTION */}
          <div className="column">
            <div className="level mb-2">
                <div className="level-left"><label className="label mb-0">Solution de référence</label></div>
                <div className="level-right">
                    <button className={`button is-small ${verifying ? 'is-loading' : 'is-primary'}`} onClick={handleVerify}>
                        <span className="icon"><i className="fas fa-play"></i></span>
                        <span>Vérifier</span>
                    </button>
                </div>
            </div>

            {verifyResult && (
                            <article className={`message is-small mb-3 ${verifyResult.success ? 'is-success' : 'is-danger'}`}>
                              <div className="message-header">
                                <p>{verifyResult.success ? "✅ Valide" : "❌ Invalide"}</p>
                                <button className="delete" onClick={() => setVerifyResult(null)}></button>
                              </div>
                              <div className="message-body p-2">
                                 {!verifyResult.success && verifyResult.feedback && (
                                    <div className="notification is-danger is-light mb-2" style={{ whiteSpace: 'pre-wrap', fontFamily: 'monospace', fontSize: '0.8em' }}>
                                        {verifyResult.feedback}
                                    </div>
                                 )}

                                 {!verifyResult.success && verifyResult.results.length > 0 && (
                                    <div>
                                        {verifyResult.results.map((res, i) => !res.passed && (
                                            <div key={i} className="is-size-7 has-text-danger">
                                                <strong>• Test #{i+1}:</strong> {res.message}
                                            </div>
                                        ))}
                                    </div>
                                 )}
                              </div>
                            </article>
                        )}

            <div style={{border: '1px solid #dbdbdb'}}>
                <Editor
                    height="200px"
                    language={exercise.language.toLowerCase()}
                    theme="vs-dark"
                    value={exercise.solutionCode}
                    onChange={v => setExercise({...exercise!, solutionCode: v || ''})}
                    options={{tabSize: 2, minimap: {enabled: false}}}
                />
            </div>
          </div>
        </div>

        <h3 className="title is-5 mt-5">Tests Unitaires ({exercise.language})</h3>
        {exercise.testCases.map((tc, idx) => (
          <div key={tc.id || idx} className="box p-3" style={{borderLeft: tc.visible ? '4px solid #48c774' : '4px solid #ccc'}}>
             <div className="level is-mobile mb-2">
                <div className="level-left">
                    <span className="tag is-dark">Test #{idx + 1}</span>
                    <span className="ml-2 is-size-7 has-text-grey">ID: {tc.id}</span>
                </div>
                <div className="level-right">
                    <label className="checkbox mr-4 is-size-7">
                        <input type="checkbox" checked={tc.visible} onChange={e => {
                           const newTests = exercise!.testCases.map((t, i) => i === idx ? {...t, visible: e.target.checked} : t);
                           setExercise({...exercise!, testCases: newTests});
                        }} /> Visible
                    </label>
                    <button className="delete is-small" onClick={() => {
                        const newTests = exercise!.testCases.filter((_, i) => i !== idx);
                        setExercise({...exercise!, testCases: newTests});
                    }}></button>
                </div>
             </div>
             <div style={{border: '1px solid #eee'}}>
                 <Editor
                    height="100px"
                    language={exercise.language.toLowerCase()}
                    theme="vs-dark"
                    value={tc.junitCode}
                    options={{ minimap: { enabled: false }, lineNumbers: 'off', tabSize: 2 }}
                    onChange={v => {
                      const newTests = exercise!.testCases.map((t, i) => i === idx ? {...t, junitCode: v || ''} : t);
                      setExercise({...exercise!, testCases: newTests});
                    }}
                 />
             </div>
          </div>
        ))}

        <button className="button is-small is-info is-light mb-5" onClick={() => {
          setExercise({
            ...exercise!,
            testCases: [...exercise!.testCases, {
                id: -Date.now(),
                junitCode: getDefaultTestCode(exercise!.language),
                visible: true,
                orderIndex: exercise!.testCases.length + 1
            }]
          });
        }}>+ Ajouter manuellement un test</button>

        <hr/>

        <div className="buttons is-right">
          <button className="button is-danger is-light" onClick={handleDelete}>Supprimer</button>
          <button className="button is-light" onClick={() => handleSave(false)}>Sauvegarder Brouillon</button>
          <button className="button is-primary" onClick={() => handleSave(true)}>{exercise.published ? "Mettre à jour" : "Valider et Publier"}</button>
        </div>
      </div>
    </section>
  );
}