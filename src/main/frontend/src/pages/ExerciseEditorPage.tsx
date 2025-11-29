import { useState, useEffect } from 'react';
import { useParams, useNavigate } from 'react-router-dom';
import Editor from '@monaco-editor/react';
import { useUser } from '../context/UserContext';

interface TestCase {
  id?: number;
  junitCode: string;
  visible: boolean;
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
  testCases: TestCase[];
}

export function ExerciseEditorPage() {
  const { exerciseId } = useParams<{ exerciseId: string }>();
  const navigate = useNavigate();

  const { logout } = useUser();

  const [exercise, setExercise] = useState<ExerciseData | null>(null);
  const [loading, setLoading] = useState(true);

  useEffect(() => {
    fetch(`/api/exercises/${exerciseId}`)
      .then(res => res.json())
      .then(data => {
        fetch(`/api/testcases/exercise/${exerciseId}`)
          .then(res => res.json())
          .then(tests => {
            setExercise({ ...data, testCases: tests });
            setLoading(false);
          });
      })
      .catch(err => console.error(err));
  }, [exerciseId]);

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
      testCases: exercise.testCases
    };

    const res = await fetch(`/api/exercises/${exercise.id}`, {
      method: 'PUT',
      headers: { 'Content-Type': 'application/json' },
      body: JSON.stringify(dto)
    });

    if (res.ok) {
      navigate('/');
    } else {
      alert("Erreur lors de la sauvegarde");
    }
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

        {/* --- HEADER --- */}
        <div className="level mb-5">
          <div className="level-left">
            <div>
              <h1 className="title">
                {exercise.published ? "Éditer l'exercice" : "Validation (Brouillon)"}
              </h1>
              <button className="button is-small is-ghost pl-0" onClick={() => navigate('/')}>
                &larr; Retour au tableau de bord
              </button>
            </div>
          </div>
          <div className="level-right">
             <button className="button is-danger is-light" onClick={handleLogout}>
              Déconnexion
            </button>
          </div>
        </div>

        <div className="field">
          <label className="label">Titre</label>
          <input className="input" value={exercise.title}
            onChange={e => setExercise({...exercise, title: e.target.value})} />
        </div>

        <div className="field">
          <label className="label">Énoncé</label>
          <textarea className="textarea" value={exercise.description} rows={4}
            onChange={e => setExercise({...exercise, description: e.target.value})} />
        </div>

        <div className="columns">
          <div className="column">
            <label className="label">Squelette (Signature)</label>
            <Editor
              height="200px"
              language="java"
              theme="vs-dark"  // Thème sombre ajouté ici
              value={exercise.functionSignature}
              onChange={v => setExercise({...exercise, functionSignature: v || ''})}
            />
          </div>
          <div className="column">
            <label className="label">Solution Complète</label>
            <Editor
              height="200px"
              language="java"
              theme="vs-dark"  // Thème sombre ajouté ici
              value={exercise.solutionCode}
              onChange={v => setExercise({...exercise, solutionCode: v || ''})}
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
             <Editor
               height="120px"
               language="java"
               theme="vs-dark"
               value={tc.junitCode}
               options={{ minimap: { enabled: false }, lineNumbers: 'off' }}
               onChange={v => {
                   const newTests = [...exercise.testCases];
                   newTests[idx].junitCode = v || '';
                   setExercise({...exercise, testCases: newTests});
               }}
             />
          </div>
        ))}

        <button className="button is-small is-info mb-5" onClick={() => {
          setExercise({
            ...exercise,
            testCases: [...exercise.testCases, {junitCode: "@Test\nvoid testNew() {\n  //...\n}", visible: false}]
          });
        }}>+ Ajouter un test</button>

        <div className="buttons is-right">
          <button className="button is-danger is-light" onClick={handleDelete}>
            Supprimer / Annuler
          </button>
          <button className="button is-light" onClick={() => handleSave(false)}>
            Sauvegarder Brouillon
          </button>
          <button className="button is-primary" onClick={() => handleSave(true)}>
            {exercise.published ? "Mettre à jour" : "Valider et Publier"}
          </button>
        </div>
      </div>
    </section>
  );
}