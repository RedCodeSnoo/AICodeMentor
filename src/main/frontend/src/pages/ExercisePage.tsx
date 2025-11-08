import { useState, useEffect } from 'react';
import { useParams } from 'react-router-dom';
import Editor from '@monaco-editor/react';

interface Exercise {
  id: number;
  title: string;
  description: string;
  functionSignature: string;
}

export function ExercisePage() {
  const { exerciseId } = useParams<{ exerciseId: string }>();
  const [exercise, setExercise] = useState<Exercise | null>(null);
  const [error, setError] = useState<string | null>(null);
  const [code, setCode] = useState<string>("");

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

  function handleEditorChange(value: string | undefined) {
    setCode(value || "");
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

        <button className="button is-primary">
          Soumettre la solution
        </button>
      </div>
    </section>
  );
}