    import { useState, useEffect } from 'react';
    import { Routes, Route, Link } from 'react-router-dom';
    import { ExercisePage } from './pages/ExercisePage';

    interface Exercise {
      id: number;
      title: string;
      description: string;
      difficulty: string;
    }

    function ExerciseList() {
      const [exercises, setExercises] = useState<Exercise[]>([]);
      const [error, setError] = useState<string | null>(null);

      useEffect(() => {
        fetch('/api/exercises')
          .then(response => {
            if (!response.ok) throw new Error(`Erreur HTTP: ${response.status}`);
            return response.json();
          })
          .then(data => setExercises(data))
          .catch(err => {
            console.error("Erreur de fetch:", err);
            setError("Impossible de charger les exercices. Le backend est-il lancé ? (Port 7001)");
          });
      }, []);

      return (
        <section className="section">
          <div className="container">
            <h1 className="title">AICodeMentor - Liste des Exercices</h1>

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
                      Aucun exercice trouvé.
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
      return (
        <Routes>
          <Route path="/" element={<ExerciseList />} />
          <Route path="/exercise/:exerciseId" element={<ExercisePage />} />
        </Routes>
      );
    }

    export default App;