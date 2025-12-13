import { useState, useEffect } from 'react';
import { Routes, Route, Link, Navigate, useNavigate } from 'react-router-dom';
import { ExercisePage } from './pages/ExercisePage';
import { LoginPage } from './pages/LoginPage';
import { ExerciseEditorPage } from './pages/ExerciseEditorPage';
import { useUser } from './context/UserContext';
import { RegisterPage } from "./pages/RegisterPage";
import { StudentDashboardPage } from "./pages/StudentDashboardPage";

interface Exercise {
  id: number;
  title: string;
  description: string;
  difficulty: string;
  published: boolean;
  createdBy: { id: number };
  createdAt: string;
  updatedAt?: string;
}

function ExerciseList() {
  const [exercises, setExercises] = useState<Exercise[]>([]);
  const [solvedIds, setSolvedIds] = useState<number[]>([]);
  const [prompt, setPrompt] = useState<string>("");
  const [isSubmitting, setIsSubmitting] = useState(false);

  const { currentUser, logout, deleteCurrentAccount } = useUser();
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

    if (currentUser.role === 'STUDENT') {
      fetch(`/api/exercises/user/${currentUser.id}/solved`)
          .then(res => res.json())
          .then((ids: number[]) => setSolvedIds(ids))
          .catch(err => console.error("Erreur chargement validés", err));
    }
  }, [currentUser]);

  const handleGenerateSubmit = async (e: React.FormEvent) => {
    e.preventDefault();
    setIsSubmitting(true);
    try {
      const response = await fetch('/api/exercises', {
        method: 'POST',
        headers: { 'Content-Type': 'application/json' },
        body: JSON.stringify({ prompt: prompt, teacherId: currentUser!.id })
      });
      if (response.ok) {
        const createdEx = await response.json();
        navigate(`/exercise/${createdEx.id}/edit`);
      }
    } catch (err) { alert("Erreur génération"); }
    finally { setIsSubmitting(false); }
  };

  const handleDeleteAccount = async () => {
    if (!window.confirm("Êtes-vous sûr de vouloir supprimer définitivement votre compte ?")) {
      return;
    }

    const success = await deleteCurrentAccount();
    if (success) {
      navigate('/login');
    } else {
      alert("Impossible de supprimer le compte.");
    }
  };

  const handleLogout = () => {
    logout();
    navigate('/login');
  };

  const getDifficultyColor = (diff: string) => {
    if (!diff) return 'is-light';
    if (diff.startsWith('L')) return 'is-success is-light';
    if (diff.startsWith('M')) return 'is-danger is-light';
    return 'is-info is-light';
  };

  const formatDate = (dateString: string) => {
    if (!dateString) return "";
    return new Date(dateString).toLocaleDateString('fr-FR', {
      day: 'numeric', month: 'short', year: 'numeric'
    });
  };

  const formatJoinDate = (dateString?: string) => {
    if (!dateString) return "";
    return new Date(dateString).toLocaleDateString('fr-FR', {
      month: 'long', year: 'numeric'
    });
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
              <div className="subtitle is-6">
                Connecté en tant que <strong>{currentUser.email}</strong>
                {(currentUser as any).createdAt && (
                    <span className="is-size-7 has-text-grey ml-2">
                      (Membre depuis {formatJoinDate((currentUser as any).createdAt)})
                    </span>
                )}
              </div>
            </div>
          </div>
          <div className="level-right">
            <div className="buttons">
                {currentUser.role === 'STUDENT' && (
                  <Link to="/dashboard" className="button is-primary is-light">
                    Mon Tableau de Bord
                  </Link>
                )}
                <button className="button is-danger" onClick={handleDeleteAccount}>
                    Supprimer mon compte
                </button>
                <button className="button is-light" onClick={handleLogout}>
                    Déconnexion
                </button>
            </div>
          </div>
        </div>

        {currentUser.role === 'TEACHER' && (
          <div className="box mb-6">
            <h2 className="title is-4">✨ Créer un nouvel exercice (IA)</h2>
            <form onSubmit={handleGenerateSubmit}>
              <div className="field has-addons">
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
            {exercises.map(ex => {
                const isSolved = solvedIds.includes(ex.id);
                return (
                  <div key={ex.id} className="column is-half">
                      <div className="card" style={{
                          height: '100%',
                          display: 'flex',
                          flexDirection: 'column',
                          border: isSolved ? '2px solid #48c774' : '1px solid #dbdbdb' // Bordure verte
                      }}>
                      <header className="card-header">
                        <p className="card-header-title">
                          {ex.title}
                          {/* Badge de difficulté */}
                          <span className={`tag ml-2 ${getDifficultyColor(ex.difficulty)}`}>
                            {ex.difficulty}
                          </span>
                          {!ex.published && <span className="tag is-warning ml-2">Brouillon</span>}

                          {/* --- BADGE VALIDÉ --- */}
                          {isSolved && (
                              <span className="tag is-success ml-auto">
                                  <span className="icon is-small mr-1"><i className="fas fa-check"></i></span>
                                  Validé
                              </span>
                            )}
                        </p>
                      </header>
                      <div className="card-content" style={{ flex: 1 }}>
                        <div className="content">{ex.description.substring(0, 100)}...</div>

                        <div className="mt-4 pt-3" style={{borderTop: '1px solid #eee'}}>
                            {/* Date de création */}
                            <p className="is-size-7 has-text-grey">
                               <i className="fas fa-calendar-plus mr-1"></i>
                               Créé le {formatDate(ex.createdAt)}
                            </p>
                            {/* Date de mise à jour (si différente) */}
                            {ex.updatedAt && ex.updatedAt !== ex.createdAt && (
                                <p className="is-size-7 has-text-grey mt-1">
                                   <i className="fas fa-edit mr-1"></i>
                                   Modifié le {formatDate(ex.updatedAt)}
                                </p>
                            )}
                        </div>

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
            )})}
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
      <Route path="/dashboard" element={currentUser ? <StudentDashboardPage /> : <Navigate to="/login" />} />
    </Routes>
  );
}

export default App;