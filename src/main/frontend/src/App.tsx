import { useState, useEffect } from 'react';
import { Routes, Route, Link, Navigate } from 'react-router-dom';
import { ExercisePage } from './pages/ExercisePage';
import { LoginPage } from './pages/LoginPage';
import { useUser } from './context/UserContext';
import { RegisterPage } from "./pages/RegisterPage";

interface Exercise {
  id: number;
  title: string;
  description: string;
  difficulty: string;
}

function ExerciseList() {
  const [exercises, setExercises] = useState<Exercise[]>([]);
  const [error, setError] = useState<string | null>(null);
  const [prompt, setPrompt] = useState<string>("");
  const [isSubmitting, setIsSubmitting] = useState(false);
  const [creationError, setCreationError] = useState<string | null>(null);
  const { currentUser } = useUser();
  const fetchExercises = async () => {
    try {
      const response = await fetch('/api/exercises');
      if (!response.ok) {
        throw new Error(`Erreur HTTP: ${response.status}`);
      }
      const data = await response.json();
      setExercises(data);
    } catch (err) {
      if (err instanceof Error) {
        setError("Impossible de charger les exercices. Le backend est-il lancé ? (Port 7001)");
      }
    }
  };

  useEffect(() => {
    fetchExercises();
  }, []);

  const handleGenerateSubmit = async (e: React.FormEvent) => {
    e.preventDefault();
    setIsSubmitting(true);
    setCreationError(null);

    const createDto = {
      prompt: prompt,
      teacherId: currentUser!.id
    };

    try {
      const response = await fetch('/api/exercises', {
        method: 'POST',
        headers: { 'Content-Type': 'application/json' },
        body: JSON.stringify(createDto)
      });

      if (!response.ok) {
        throw new Error(`Le serveur a retourné une erreur: ${response.status}`);
      }

      setPrompt("");
      await fetchExercises();

    } catch (err) {
      if (err instanceof Error) {
        setCreationError(err.message);
      }
    } finally {
      setIsSubmitting(false);
    }
  };

  if (!currentUser) {
    return <Navigate to="/login" replace />;
  }

  return (
    <section className="section">
      <div className="container">

        {currentUser.role === 'TEACHER' && (
          <div className="box">
            <h2 className="title is-4">Générer un Exercice (Enseignant)</h2>
            <form onSubmit={handleGenerateSubmit}>
              <div className="field">
                <label className="label">Prompt pour le LLM</label>
                <div className="control">
                  <textarea
                    className="textarea"
                    placeholder="Ex: Un exercice sur les boucles for en Java..."
                    value={prompt}
                    onChange={(e) => setPrompt(e.target.value)}
                    disabled={isSubmitting}
                  />
                </div>
              </div>

              <div className="field">
                <div className="control">
                  <button
                    type="submit"
                    className={`button is-primary ${isSubmitting ? 'is-loading' : ''}`}
                    disabled={isSubmitting}
                  >
                    Générer l'exercice
                  </button>
                </div>
              </div>

              {creationError && (
                <div className="notification is-danger is-light">
                  {creationError}
                </div>
              )}
            </form>
          </div>
        )}

        <h1 className="title">Liste des Exercices Disponibles</h1>

        {error && <div className="notification is-danger">{error}</div>}

        <table className="table is-striped is-fullwidth is-hoverable">
          <thead>
            <tr>
              <th>ID</th>
              <th>Titre</th>
              <th>Difficulté</th>
              <th>Description</th>
            </tr>
          </thead>
          <tbody>
            {exercises.length > 0 ? (
              exercises.map(exercise => (
                <tr key={exercise.id}>
                  <td>{exercise.id}</td>
                  <td>
                    <Link to={`/exercise/${exercise.id}`}>
                      {exercise.title}
                    </Link>
                  </td>
                  <td>{exercise.difficulty}</td>
                  <td>{exercise.description}</td>
                </tr>
              ))
            ) : (
              <tr>
                <td colSpan={4} className="has-text-centered">
                  {error ? "Erreur" : "Aucun exercice trouvé."}
                </td>
              </tr>
            )}
          </tbody>
        </table>
      </div>
    </section>
  );
}

function App() {
  const { currentUser } = useUser();
  return (
    <Routes>
      <Route path="/login" element={<LoginPage />} />
      <Route path="/register" element={<RegisterPage />} />

      <Route
        path="/"
        element={
          currentUser ? <ExerciseList /> : <Navigate to="/login" replace />
        }
      />

      <Route
        path="/exercise/:exerciseId"
        element={
          currentUser ? <ExercisePage /> : <Navigate to="/login" replace />
        }
      />
    </Routes>
  );
}

export default App;