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
  testCaseId: number;
  passed: boolean;
  message: string;
  hint: string;
}

interface SubmissionResult {
  globalStatus: string;
  feedback: string;
  results: TestResult[];
}


export function ExercisePage() {
  const { exerciseId } = useParams<{ exerciseId: string }>();
  const { currentUser, logout } = useUser();
  const navigate = useNavigate();

  const [exercise, setExercise] = useState<Exercise | null>(null);
  const [error, setError] = useState<string | null>(null);
  const [code, setCode] = useState<string>("");

  const [isSubmitting, setIsSubmitting] = useState(false);
  const [submissionResult, setSubmissionResult] = useState<SubmissionResult | null>(null);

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
        headers: {
          'Content-Type': 'application/json',
        },
        body: JSON.stringify(createAnswerDTO),
      });

      const result: SubmissionResult = await response.json();

      if (!response.ok) {
        throw new Error(result.feedback || `Erreur lors de la soumission: ${response.statusText}`);
      }

      setSubmissionResult(result);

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

  if (error) {
    return (
      <section className="section">
        <div className="container">
          <div className="notification is-danger">{error}</div>
        </div>
      </section>
    );
  }

  if (!exercise) {
    return (
      <section className="section">
        <div className="container">
          <p className="title is-4">Chargement...</p>
        </div>
      </section>
    );
  }

  return (
    <section className="section">
      <div className="container">
        {/* Header avec titre et bouton de déconnexion */}
        <div className="level mb-5">
          <div className="level-left">
            <div className="level-item">
              <h1 className="title">{exercise.title}</h1>
            </div>
          </div>
          <div className="level-right">
            <div className="level-item">
              <div className="buttons">
                <button
                  className="button is-light"
                  onClick={() => navigate('/')}
                >
                  <span>Retour aux exercices</span>
                </button>
                {currentUser && (
                  <button
                    className="button is-danger is-light"
                    onClick={handleLogout}
                  >
                    <span>Déconnexion</span>
                  </button>
                )}
              </div>
            </div>
          </div>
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

        <div className="content">
          <p>{exercise.description}</p>
        </div>

        <h2 className="subtitle is-4">Votre Code</h2>
        <div className="box" style={{ padding: 0 }}>
          <Editor
            height="40vh"
            language="java"
            theme="vs-dark"
            value={code}
            onChange={handleEditorChange}
          />
        </div>
        <button
          className={`button is-primary is-medium ${isSubmitting ? 'is-loading' : ''}`}
          onClick={handleSubmit}
          disabled={isSubmitting}
        >
          <span>Soumettre la solution</span>
        </button>

        {submissionResult && (
          <div style={{ marginTop: '20px' }}>
            <div className={`notification ${
              submissionResult.globalStatus === 'FAILED' || submissionResult.globalStatus === 'ERROR'
              ? 'is-danger'
              : 'is-success'
            }`}>
              <p className="is-size-5 has-text-weight-bold">{submissionResult.feedback}</p>
            </div>
            {submissionResult.results && submissionResult.results.length > 0 && (
              <table className="table is-fullwidth is-bordered is-striped">
                <thead>
                  <tr>
                    <th>Test</th>
                    <th>Résultat</th>
                    <th>Indice</th>
                  </tr>
                </thead>
                <tbody>
                  {submissionResult.results.map((res) => (
                    <tr key={res.testCaseId}>
                      <td>Test #{res.testCaseId}</td>
                      <td>
                        {res.passed ? (
                          <span className="tag is-success is-medium">
                            <span>Réussi</span>
                          </span>
                        ) : (
                          <span className="tag is-danger is-medium">
                            <span>Échoué</span>
                          </span>
                        )}
                      </td>
                      <td>
                        {res.passed ? (
                          <span className="has-text-success">✓ Parfait !</span>
                        ) : (
                          <span className="has-text-danger">{res.hint}</span>
                        )}
                      </td>
                    </tr>
                  ))}
                </tbody>
              </table>
            )}
          </div>
        )}

      </div>
    </section>
  );
}