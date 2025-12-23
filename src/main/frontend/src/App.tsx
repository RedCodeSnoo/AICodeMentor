import { useState, useEffect, useRef } from 'react';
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
    language: string; // [MODIF] Ajout du champ langage
    published: boolean;
    createdBy: { id: number };
    createdAt: string;
    updatedAt?: string;
}

function ExerciseList() {
    const [exercises, setExercises] = useState<Exercise[]>([]);
    const [solvedIds, setSolvedIds] = useState<number[]>([]);

    const [prompt, setPrompt] = useState<string>("");
    const [language, setLanguage] = useState<string>("JAVA");
    const [isSubmitting, setIsSubmitting] = useState(false);
    const [streamLog, setStreamLog] = useState("");
    const [abortController, setAbortController] = useState<AbortController | null>(null);
    const logContainerRef = useRef<HTMLDivElement>(null);

    const { currentUser, logout, deleteCurrentAccount } = useUser();
    const navigate = useNavigate();

    useEffect(() => {
        if (logContainerRef.current) {
            logContainerRef.current.scrollTop = logContainerRef.current.scrollHeight;
        }
    }, [streamLog]);

    useEffect(() => {
        if (!currentUser) return;
        let url = '/api/exercises';
        if (currentUser.role === 'TEACHER') url = `/api/exercises/teacher/${currentUser.id}`;

        fetch(url)
            .then(res => res.json())
            .then((data: Exercise[]) => {
                if (currentUser.role === 'STUDENT') setExercises(data.filter(e => e.published));
                else setExercises(data.sort((a, b) => b.id - a.id));
            })
            .catch(err => console.error(err));

        if (currentUser.role === 'STUDENT') {
            fetch(`/api/exercises/user/${currentUser.id}/solved`)
                .then(res => res.json())
                .then(ids => setSolvedIds(ids))
                .catch(console.error);
        }
    }, [currentUser]);

    const handleGenerateSubmit = async (e: React.FormEvent) => {
        e.preventDefault();
        if (!prompt.trim()) return;

        const controller = new AbortController();
        setAbortController(controller);

        setIsSubmitting(true);
        setStreamLog("🚀 Initialisation du flux IA...\n");

        try {
            const response = await fetch('/api/exercises/generate/stream', {
                method: 'POST',
                headers: { 'Content-Type': 'application/json' },
                signal: controller.signal,
                body: JSON.stringify({
                    prompt: prompt,
                    teacherId: currentUser!.id,
                    language: language
                })
            });

            if (!response.ok) throw new Error(`Erreur HTTP: ${response.status}`);

            const reader = response.body?.getReader();
            const decoder = new TextDecoder();

            if (!reader) throw new Error("Impossible de lire le flux.");

            let fullText = "";
            while (true) {
                const { done, value } = await reader.read();
                if (done) break;

                const chunk = decoder.decode(value, { stream: true });
                fullText += chunk;
                setStreamLog(prev => prev + chunk);

                if (fullText.includes("[STEP]DONE:")) {
                    const match = fullText.match(/\[STEP\]DONE:(\d+)/);
                    if (match && match[1]) {
                        const newId = match[1];
                        setTimeout(() => {
                            navigate(`/exercise/${newId}/edit`);
                        }, 1000);
                        return;
                    }
                }
            }

        } catch (err: any) {
            if (err.name === 'AbortError') {
                console.log("Fetch annulé par l'utilisateur");
            } else {
                console.error(err);
                setStreamLog(prev => prev + `\n\n❌ ERREUR : ${err.message}`);
                setTimeout(() => setIsSubmitting(false), 5000);
            }
        } finally {
            setAbortController(null);
        }
    };

    const handleStopGeneration = () => {
        if (abortController) {
            abortController.abort(); // Coupe la requête Fetch
            setAbortController(null);
            setStreamLog(prev => prev + "\n\n🛑 Génération interrompue par l'utilisateur.");
            setIsSubmitting(false); // Réactive le formulaire
        }
    };

    const handleDeleteAccount = async () => {
        if (confirm("Supprimer le compte ?")) {
            if (await deleteCurrentAccount()) navigate('/login');
        }
    };

    const handleLogout = () => { logout(); navigate('/login'); };

    const getDifficultyColor = (diff: string) => {
        if (!diff) return 'is-light';
        if (diff.startsWith('L')) return 'is-success is-light';
        if (diff.startsWith('M')) return 'is-danger is-light';
        return 'is-info is-light';
    };

    if (!currentUser) return <Navigate to="/login" replace />;

    return (
        <section className="section">
            <div className="container">
                <div className="level mb-6">
                    <div className="level-left">
                        <div>
                            <h1 className="title">{currentUser.role === 'TEACHER' ? "Mes Exercices" : "Exercices"}</h1>
                            <div className="subtitle is-6">Connecté en tant que <strong>{currentUser.email}</strong></div>
                        </div>
                    </div>
                    <div className="level-right">
                        <div className="buttons">
                            {currentUser.role === 'STUDENT' && <Link to="/dashboard" className="button is-primary is-light">Tableau de Bord</Link>}
                            <button className="button is-danger" onClick={handleDeleteAccount}>Supprimer compte</button>
                            <button className="button is-light" onClick={handleLogout}>Déconnexion</button>
                        </div>
                    </div>
                </div>

                {currentUser.role === 'TEACHER' && (
                    <div className="box mb-6 has-background-info-light" style={{ borderLeft: '5px solid #3298dc' }}>
                        <h2 className="title is-4 has-text-info-dark">✨ Générateur d'Exercice IA</h2>

                        {isSubmitting ? (
                            <div className="message is-dark">
                                <div className="message-header" style={{ display: 'flex', justifyContent: 'space-between', alignItems: 'center' }}>
                                    <p>Génération en cours...</p>
                                    <button
                                        className="button is-danger is-small is-rounded"
                                        onClick={handleStopGeneration}>
                                        Arrêter
                                    </button>

                                </div>
                                <div className="message-body p-0">
                                    <div ref={logContainerRef} className="p-4" style={{
                                        backgroundColor: '#1e1e1e', color: '#00ff41',
                                        fontFamily: 'monospace', whiteSpace: 'pre-wrap',
                                        maxHeight: '300px', overflowY: 'auto'
                                    }}>
                                        {streamLog}
                                        <span className="animate__animated animate__flash animate__infinite">_</span>
                                    </div>
                                </div>
                            </div>
                        ) : (
                            <form onSubmit={handleGenerateSubmit}>
                                <div className="field has-addons">
                                    <div className="control">
                                        <span className="select is-medium">
                                            <select value={language} onChange={(e) => setLanguage(e.target.value)}>
                                                <option value="JAVA">Java</option>
                                                <option value="PYTHON">Python</option>
                                                <option value="JAVASCRIPT">JavaScript</option>
                                                <option value="C">C</option>
                                            </select>
                                        </span>
                                    </div>

                                    <div className="control is-expanded">
                                        <input className="input is-medium" type="text"
                                               placeholder={language === 'JAVA' ? "Ex: Exercice sur les Stream en Java..." : (language === 'PYTHON' ? "Ex: List comprehensions..." : "Ex: Pointeurs...")}
                                               value={prompt} onChange={(e) => setPrompt(e.target.value)}
                                        />
                                    </div>
                                    <div className="control">
                                        <button type="submit" className="button is-primary is-medium">Générer</button>
                                    </div>
                                </div>
                            </form>
                        )}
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
                                    border: isSolved ? '2px solid #48c774' : '1px solid #dbdbdb',
                                    boxShadow: isSolved ? '0 0 10px rgba(72, 199, 116, 0.2)' : ''
                                }}>
                                    <header className="card-header">
                                        <p className="card-header-title">
                                            {ex.title}
                                            <span className={`tag ml-2 ${getDifficultyColor(ex.difficulty)}`}>{ex.difficulty}</span>
                                            {/* [MODIF] Affichage du badge langage */}
                                            <span className="tag is-info is-light ml-2" style={{fontWeight: 'bold'}}>{ex.language}</span>

                                            {!ex.published && <span className="tag is-warning ml-2">Brouillon</span>}
                                            {isSolved && <span className="tag is-success ml-auto"><span className="icon is-small mr-1"><i className="fas fa-check"></i></span>Validé</span>}
                                        </p>
                                    </header>
                                    <div className="card-content" style={{ flex: 1 }}>
                                        <div className="content">{ex.description?.substring(0, 100)}...</div>
                                        <p className="is-size-7 has-text-grey mt-2">Créé le {new Date(ex.createdAt).toLocaleDateString()}</p>
                                    </div>
                                    <footer className="card-footer">
                                        <Link to={currentUser.role === 'TEACHER' ? `/exercise/${ex.id}/edit` : `/exercise/${ex.id}`}
                                              className="card-footer-item">
                                            {currentUser.role === 'TEACHER' ? "Modifier" : "Commencer"}
                                        </Link>
                                    </footer>
                                </div>
                            </div>
                        );
                    })}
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