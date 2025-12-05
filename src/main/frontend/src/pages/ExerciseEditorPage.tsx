import { useState, useEffect } from 'react';
import { useParams, useNavigate } from 'react-router-dom';
import Editor from '@monaco-editor/react';
import { useUser } from '../context/UserContext';

// --- Composant pour la retouche IA ---
const AiRefineInput = ({ onRefine, loading }: { onRefine: (prompt: string) => void, loading: boolean }) => {
  const [input, setInput] = useState("");
  return (
    <div className="field has-addons mt-2 mb-4">
      <div className="control is-expanded">
        <input
          className="input is-small"
          type="text"
          placeholder="Ex: Reformule, Ajoute un cas limite..."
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

// Mise à jour de l'interface pour inclure les concepts
interface ExerciseData {
  id: number;
  title: string;
  description: string;
  difficulty: string;
  language: string;
  functionSignature: string;
  solutionCode: string;
  published: boolean;
  concepts: { id: number, name: string }[]; // <--- Les concepts reçus du backend
  testCases: TestCase[];
}

export function ExerciseEditorPage() {
  const { exerciseId } = useParams<{ exerciseId: string }>();
  const navigate = useNavigate();
  const { logout } = useUser();

  const [exercise, setExercise] = useState<ExerciseData | null>(null);
  const [loading, setLoading] = useState(true);
  const [refining, setRefining] = useState(false);

  // Nouvel état pour l'input d'ajout de concept
  const [newConcept, setNewConcept] = useState("");

  useEffect(() => {
    fetch(`/api/exercises/${exerciseId}`)
      .then(res => res.json())
      .then(data => {
        // On récupère aussi les tests
        fetch(`/api/testcases/exercise/${exerciseId}`)
          .then(res => res.json())
          .then(tests => {
            // Si data.concepts est null (cas vieux exercices), on met un tableau vide
            const loadedConcepts = data.concepts || [];
            setExercise({ ...data, concepts: loadedConcepts, testCases: tests });
            setLoading(false);
          });
      })
      .catch(err => console.error(err));
  }, [exerciseId]);

  const handleRefine = async (targetType: 'TITLE' | 'DESCRIPTION' | 'SIGNATURE' | 'SOLUTION' | 'TEST', instruction: string, targetId?: number) => {
    if (!exercise) return;
    setRefining(true);
    let currentContent = "";

    if (targetType === 'TEST' && targetId !== undefined) {
      // On trouve le test dans la liste locale (même s'il n'est pas en base)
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
            setExercise({...exercise, title: data.result});
        } else if (targetType === 'DESCRIPTION') {
            setExercise({...exercise, description: data.result});
        } else if (targetType === 'SIGNATURE') {
            setExercise({...exercise, functionSignature: data.result});
        } else if (targetType === 'SOLUTION') {
            setExercise({...exercise, solutionCode: data.result});
        } else if (targetType === 'TEST' && targetId !== undefined) {
            const newTests = exercise.testCases.map(tc =>
                tc.id === targetId ? {...tc, junitCode: data.result} : tc
            );
            setExercise({...exercise, testCases: newTests});
        }
      } else {
        alert("Erreur IA: " + (data.message || "Une erreur est survenue"));
      }
    } catch (err) {
      console.error(err);
      alert("Erreur de communication avec l'IA");
    } finally {
      setRefining(false);
    }
  };

  // --- Gestion des Concepts (Tags) ---
  const handleAddConcept = () => {
    if (!newConcept.trim() || !exercise) return;
    // On ajoute visuellement le concept (l'ID temporaire négatif évite les conflits de clés React)
    const conceptToAdd = { id: -Date.now(), name: newConcept.trim() };
    setExercise({ ...exercise, concepts: [...exercise.concepts, conceptToAdd] });
    setNewConcept("");
  };

  const handleRemoveConcept = (index: number) => {
    if (!exercise) return;
    const newConcepts = [...exercise.concepts];
    newConcepts.splice(index, 1);
    setExercise({ ...exercise, concepts: newConcepts });
  };
  // -----------------------------------

  const handleSave = async (publish: boolean) => {
    if (!exercise) return;

    // On prépare le DTO. Pour les concepts, on envoie juste la liste des noms (strings).
    const dto = {
      title: exercise.title,
      description: exercise.description,
      difficulty: exercise.difficulty,
      language: exercise.language,
      functionSignature: exercise.functionSignature,
      solutionCode: exercise.solutionCode,
      published: publish,
      concepts: exercise.concepts.map(c => c.name), // <--- Mapping important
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
    await fetch(`/api/exercises/${exerciseId}`, { method: 'DELETE' });
    navigate('/');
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

        <div className="field">
          <label className="label">Titre</label>
          <input className="input" value={exercise.title} onChange={e => setExercise({...exercise, title: e.target.value})} />
           <AiRefineInput loading={refining} onRefine={(txt) => handleRefine('TITLE', txt)} />
        </div>

        {/* --- NOUVEAU BLOC : Gestion des Concepts --- */}
        <div className="field">
          <label className="label">Concepts & Mots-clés</label>
          <div className="box" style={{ padding: '1rem' }}>
            <div className="tags are-medium mb-3">
              {exercise.concepts && exercise.concepts.length > 0 ? (
                exercise.concepts.map((c, idx) => (
                  <span key={c.id || idx} className="tag is-info is-light">
                    {c.name}
                    <button className="delete is-small" onClick={() => handleRemoveConcept(idx)}></button>
                  </span>
                ))
              ) : (
                <span className="has-text-grey is-size-7">Aucun concept associé. Ajoutez-en ci-dessous.</span>
              )}
            </div>
            <div className="field has-addons">
              <div className="control">
                <input
                  className="input is-small"
                  type="text"
                  placeholder="Nouveau concept (ex: Boucles)"
                  value={newConcept}
                  onChange={e => setNewConcept(e.target.value)}
                  onKeyDown={e => { if(e.key === 'Enter') handleAddConcept(); }}
                />
              </div>
              <div className="control">
                <button className="button is-small is-success" onClick={handleAddConcept}>
                  + Ajouter
                </button>
              </div>
            </div>
          </div>
        </div>
        {/* ------------------------------------------- */}

        <div className="field">
          <label className="label">Énoncé</label>
          <textarea className="textarea" value={exercise.description} rows={4} onChange={e => setExercise({...exercise, description: e.target.value})} />
          <AiRefineInput loading={refining} onRefine={(txt) => handleRefine('DESCRIPTION', txt)} />
        </div>

        <div className="columns">
          <div className="column">
            <label className="label">Squelette (Signature)</label>
            <Editor height="200px" language="java" theme="vs-dark" value={exercise.functionSignature} onChange={v => setExercise({...exercise, functionSignature: v || ''})} />
            <AiRefineInput loading={refining} onRefine={(txt) => handleRefine('SIGNATURE', txt)} />
          </div>
          <div className="column">
            <label className="label">Solution Complète</label>
            <Editor height="200px" language="java" theme="vs-dark" value={exercise.solutionCode} onChange={v => setExercise({...exercise, solutionCode: v || ''})} />
            <AiRefineInput loading={refining} onRefine={(txt) => handleRefine('SOLUTION', txt)} />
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
                           const newTests = [...exercise.testCases];
                           newTests[idx].visible = e.target.checked;
                           setExercise({...exercise, testCases: newTests});
                        }} /> Visible par l'étudiant
                    </label>
                    <button className="delete" onClick={() => {
                        const newTests = exercise.testCases.filter((_, i) => i !== idx);
                        setExercise({...exercise, testCases: newTests});
                    }}></button>
                </div>
             </div>
             <Editor height="120px" language="java" theme="vs-dark" value={tc.junitCode} options={{ minimap: { enabled: false }, lineNumbers: 'off' }} onChange={v => {
                   const newTests = [...exercise.testCases];
                   newTests[idx].junitCode = v || '';
                   setExercise({...exercise, testCases: newTests});
               }} />
             {tc.id && (<AiRefineInput loading={refining} onRefine={(txt) => handleRefine('TEST', txt, tc.id)} />)}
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