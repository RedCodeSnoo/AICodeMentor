import { useState, useEffect } from 'react';
import { useParams } from 'react-router-dom';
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
  const { currentUser } = useUser();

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
        <h1 className="title">{exercise.title}</h1>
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
          className={`button is-primary ${isSubmitting ? 'is-loading' : ''}`}
          onClick={handleSubmit}
          disabled={isSubmitting}
        >
          Soumettre la solution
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
              <table className="table is-fullwidth is-bordered">
                <thead>
                  <tr>
                    <th>Test</th>
                    <th>Résultat</th>
                    <th>Indice (tel que demandé par le sujet)</th>
                  </tr>
                </thead>
                <tbody>
                  {submissionResult.results.map((res) => (
                    <tr key={res.testCaseId}>
                      <td>Test (ID: {res.testCaseId})</td>
                      <td>
                        {res.passed ? (
                          <span className="tag is-success">Réussi</span>
                        ) : (
                          <span className="tag is-danger">Échoué</span>
                        )}
                      </td>
                      <td>
                        {res.passed ? 'OK' : res.hint}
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