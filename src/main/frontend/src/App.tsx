import { useState, useEffect } from 'react';
import { Routes, Route, Link, Navigate, useNavigate } from 'react-router-dom';
import { ExercisePage } from './pages/ExercisePage';
import { LoginPage } from './pages/LoginPage';
import { ExerciseEditorPage } from './pages/ExerciseEditorPage';
import { useUser } from './context/UserContext';
import { RegisterPage } from "./pages/RegisterPage";

interface Exercise {
  id: number;
  title: string;
  description: string;
  difficulty: string;
  published: boolean;
  createdBy: { id: number };
}

function ExerciseList() {
  const [exercises, setExercises] = useState<Exercise[]>([]);
  const [prompt, setPrompt] = useState<string>("");
  const [difficulty, setDifficulty] = useState<string>("L1");
  const [isSubmitting, setIsSubmitting] = useState(false);

  const { currentUser, logout } = useUser();
  const navigate = useNavigate();

  useEffect(() => {
    if (!currentUser) return;

    let url = '/api/exercises';
    if (currentUser.role === 'TEACHER') {
        url = `/api/exercises/teacher/${currentUser.id}`;
    }

    fetch(url)
      .then(res => {
        if (!res.ok) throw new Error("Erreur chargement");
        return res.json();
      })
      .then((data: Exercise[]) => {
        if (currentUser.role === 'STUDENT') {
            setExercises(data.filter(e => e.published));
        } else {
            setExercises(data);
        }
      })
      .catch(err => console.error(err));
  }, [currentUser]);

  const handleGenerateSubmit = async (e: React.FormEvent) => {
    e.preventDefault();
    setIsSubmitting(true);
    try {
      const response = await fetch('/api/exercises', {
        method: 'POST',
        headers: { 'Content-Type': 'application/json' },
        body: JSON.stringify({
            prompt: prompt,
            difficulty: difficulty,
            teacherId: currentUser!.id
        })
      });
      if (response.ok) {
        const createdEx = await response.json();
        navigate(`/exercise/${createdEx.id}/edit`);
      }
    } catch (err) { alert("Erreur génération"); }
    finally { setIsSubmitting(false); }
  };

  const handleLogout = () => {
    logout();
    navigate('/login');
  };

  if (!currentUser) return <Navigate to="/login" replace />;

  return (
    <section className="section">
      <div className="container">

        <div className="level mb-6">
          <div className="level-left">
            <div>
              <h1 className="title">
                {currentUser.role === 'TEACHER' ? "Mes Exercices" : "Exercices Disponibles"}
              </h1>
              <p className="subtitle is-6">
                Connecté en tant que <strong>{currentUser.email}</strong>
              </p>
            </div>
          </div>
          <div className="level-right">
            <button className="button is-danger is-light" onClick={handleLogout}>
              Déconnexion
            </button>
          </div>
        </div>

        {currentUser.role === 'TEACHER' && (
          <div className="box mb-6">
            <h2 className="title is-4">✨ Créer un nouvel exercice (IA)</h2>
            <form onSubmit={handleGenerateSubmit}>
              <div className="field has-addons">
              {/* 3. AJOUT DU SÉLECTEUR VISUEL ICI */}
              <div className="control">
                <div className="select is-medium">
                  <select value={difficulty} onChange={(e) => setDifficulty(e.target.value)}>
                    <option value="L1">L1</option>
                    <option value="L2">L2</option>
                    <option value="L3">L3</option>
                    <option value="M1">M1</option>
                    <option value="M2">M2</option>
                  </select>
                </div>
              </div>

                <div className="control is-expanded">
                  <input className="input is-medium" type="text"
                    placeholder="Ex: Exercice sur les Stream en Java pour débutants..."
                    value={prompt} onChange={(e) => setPrompt(e.target.value)}
                    disabled={isSubmitting}
                  />
                </div>
                <div className="control">
                  <button type="submit" className={`button is-primary is-medium ${isSubmitting ? 'is-loading' : ''}`}>
                    Générer
                  </button>
                </div>
              </div>
            </form>
          </div>
        )}

        <div className="columns is-multiline">
            {exercises.map(ex => (
              <div key={ex.id} className="column is-half">
                <div className="card">
                  <header className="card-header">
                    <p className="card-header-title">
                      {ex.title}
                      {!ex.published && <span className="tag is-warning ml-2">Brouillon</span>}
                    </p>
                  </header>
                  <div className="card-content">
                    <div className="content">{ex.description.substring(0, 100)}...</div>
                  </div>
                  <footer className="card-footer">
                    {currentUser.role === 'TEACHER' ? (
                        <Link to={`/exercise/${ex.id}/edit`} className="card-footer-item">Modifier / Publier</Link>
                    ) : (
                        <Link to={`/exercise/${ex.id}`} className="card-footer-item has-text-primary font-weight-bold">Commencer</Link>
                    )}
                  </footer>
                </div>
              </div>
            ))}
            {exercises.length === 0 && <p>Aucun exercice trouvé.</p>}
        </div>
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
      <Route path="/" element={currentUser ? <ExerciseList /> : <Navigate to="/login" />} />
      <Route path="/exercise/:exerciseId" element={currentUser ? <ExercisePage /> : <Navigate to="/login" />} />
      <Route path="/exercise/:exerciseId/edit" element={currentUser ? <ExerciseEditorPage /> : <Navigate to="/login" />} />
    </Routes>
  );
}

export default App;