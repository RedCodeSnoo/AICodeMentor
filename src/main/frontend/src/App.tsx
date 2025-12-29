import * as React from 'react';
import { useState, useEffect, useRef } from 'react';
import { Routes, Route, Link, Navigate, useNavigate } from 'react-router-dom';
import { ExercisePage } from './pages/ExercisePage';
import { LoginPage } from './pages/LoginPage';
import { ExerciseEditorPage } from './pages/ExerciseEditorPage';
import { useUser } from './context/UserContext';
import { RegisterPage } from "./pages/RegisterPage";
import { StudentDashboardPage } from "./pages/StudentDashboardPage";

// --- INTERFACES & HELPERS ---

interface Exercise {
    id: number;
    title: string;
    description: string;
    difficulty: string;
    language: string;
    published: boolean;
    createdBy: { id: number };
    createdAt: string;
    updatedAt?: string;
    concepts?: { id: number, name: string }[];
}

// Pour trier correctement les niveaux (sinon L3 arrive alphabétiquement après M1)
const difficultyRank: Record<string, number> = {
    'L1': 1, 'L2': 2, 'L3': 3, 'M1': 4, 'M2': 5
};

function ExerciseList() {
    // --- ÉTATS DONNÉES ---
    const [exercises, setExercises] = useState<Exercise[]>([]);
    const [solvedIds, setSolvedIds] = useState<number[]>([]);
    const [loading, setLoading] = useState(true);

    // --- ÉTATS GÉNÉRATION IA (TEACHER) ---
    const [prompt, setPrompt] = useState<string>("");
    const [genLanguage, setGenLanguage] = useState<string>("JAVA"); // Renommé pour éviter conflit avec le filtre
    const [isSubmitting, setIsSubmitting] = useState(false);
    const [streamLog, setStreamLog] = useState("");
    const [abortController, setAbortController] = useState<AbortController | null>(null);
    const logContainerRef = useRef<HTMLDivElement | null>(null);

    // --- ÉTATS RECHERCHE & FILTRES (NOUVEAU) ---
    const [searchTerm, setSearchTerm] = useState("");
    const [difficultyFilter, setDifficultyFilter] = useState("ALL");
    const [sortOption, setSortOption] = useState("DATE_DESC");

    const { currentUser, logout, deleteCurrentAccount } = useUser();
    const navigate = useNavigate();

    // --- EFFETS ---

    // Scroll automatique des logs
    useEffect(() => {
        if (logContainerRef.current) {
            logContainerRef.current.scrollTop = logContainerRef.current.scrollHeight;
        }
    }, [streamLog]);

    // Chargement des exercices
    useEffect(() => {
        if (!currentUser) return;

        const fetchExercises = async () => {
            try {
                let url = '/api/exercises';
                if (currentUser.role === 'TEACHER') url = `/api/exercises/teacher/${currentUser.id}`;

                const res = await fetch(url);
                const data: Exercise[] = await res.json();

                // Si étudiant, on ne garde que les publiés.
                if (currentUser.role === 'STUDENT') {
                    setExercises(data.filter(e => e.published));
                } else {
                    setExercises(data);
                }

                if (currentUser.role === 'STUDENT') {
                    const solvedRes = await fetch(`/api/exercises/user/${currentUser.id}/solved`);
                    const solvedData = await solvedRes.json();
                    setSolvedIds(solvedData);
                }
                setLoading(false);
            } catch (err) {
                console.error(err);
                setLoading(false);
            }
        };

        void fetchExercises();
    }, [currentUser]);

    // --- LOGIQUE GÉNÉRATION IA ---

    const handleGenerateSubmit = async (e: React.FormEvent) => {
        e.preventDefault();
        if (!prompt.trim()) return;

        const controller = new AbortController();
        setAbortController(controller);

        setIsSubmitting(true);
        setStreamLog("🚀 Initialisation du flux IA...\n");

        const finalizeWithError = (message: string) => {
            console.error(message);
            setStreamLog(prev => prev + `\n\n❌ ERREUR : ${message}`);
            setTimeout(() => setIsSubmitting(false), 5000);
        };

        try {
            const response = await fetch('/api/exercises/generate/stream', {
                method: 'POST',
                headers: { 'Content-Type': 'application/json' },
                signal: controller.signal,
                body: JSON.stringify({
                    prompt: prompt,
                    teacherId: currentUser!.id,
                    language: genLanguage
                })
            });

            if (!response.ok) return finalizeWithError(`Erreur HTTP: ${response.status}`);

            if (!response.body) return finalizeWithError("Impossible de lire le flux : body est null");

            const reader = response.body.getReader();
            const decoder = new TextDecoder();

            let fullText = "";
            while (true) {
                const { done, value } = await reader.read();
                if (done) break;

                const chunk = decoder.decode(value, { stream: true });
                fullText += chunk;
                setStreamLog(prev => prev + chunk);

                if (fullText.includes("[STEP]DONE:")) {
                    const match = fullText.match(/\[STEP]DONE:(\d+)/);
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
            abortController.abort();
            setAbortController(null);
            setStreamLog(prev => prev + "\n\n🛑 Génération interrompue par l'utilisateur.");
            setIsSubmitting(false);
        }
    };

    // --- LOGIQUE FILTRE & TRI ---

    const filteredExercises = exercises
        .filter(ex => {
            const lowerTerm = searchTerm.toLowerCase();
            const matchesSearch =
                ex.title.toLowerCase().includes(lowerTerm) ||
                ex.description.toLowerCase().includes(lowerTerm) ||
                ex.language.toLowerCase().includes(lowerTerm);

            const matchesDiff = difficultyFilter === "ALL" || ex.difficulty === difficultyFilter;

            return matchesSearch && matchesDiff;
        })
        .sort((a, b) => {
            switch (sortOption) {
                case "DATE_ASC":
                    return new Date(a.createdAt).getTime() - new Date(b.createdAt).getTime();
                case "DIFF_ASC":
                    return (difficultyRank[a.difficulty] || 0) - (difficultyRank[b.difficulty] || 0);
                case "DIFF_DESC":
                    return (difficultyRank[b.difficulty] || 0) - (difficultyRank[a.difficulty] || 0);
                case "DATE_DESC":
                default:
                    return new Date(b.createdAt).getTime() - new Date(a.createdAt).getTime();
            }
        });

    // --- ACTIONS UTILISATEUR ---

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
    if (loading) return <div className="section"><button className="button is-loading is-large is-white is-centered">Loading</button></div>;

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

                {/* ZONE GÉNÉRATEUR IA (Visible uniquement pour les profs) */}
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
                                            <select value={genLanguage} onChange={(e) => setGenLanguage(e.target.value)}>
                                                <option value="JAVA">Java</option>
                                                <option value="PYTHON">Python</option>
                                                <option value="JAVASCRIPT">JavaScript</option>
                                                <option value="C">C</option>
                                            </select>
                                        </span>
                                    </div>

                                    <div className="control is-expanded">
                                        <input className="input is-medium" type="text"
                                               placeholder={genLanguage === 'JAVA' ? "Ex: Exercice sur les Stream en Java..." : (genLanguage === 'PYTHON' ? "Ex: List comprehensions..." : "Ex: Pointeurs...")}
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

                {/* ZONE BARRE DE RECHERCHE ET FILTRES*/}
                <div className="box has-background-dark mb-5">
                    <div className="columns">
                        {/* Recherche */}
                        <div className="column is-6">
                            <div className="field">
                                <label className="label is-small has-text-white">Rechercher</label>
                                <div className="control">
                                    <input
                                        className="input"
                                        type="text"
                                        placeholder="Titre, langage, description..."
                                        value={searchTerm}
                                        onChange={(e) => setSearchTerm(e.target.value)}
                                    />
                                </div>
                            </div>
                        </div>

                        {/* Filtre Difficulté */}
                        <div className="column is-3">
                            <div className="field">
                                <label className="label is-small has-text-white">Difficulté</label>
                                <div className="control">
                                    <div className="select is-fullwidth">
                                        <select value={difficultyFilter} onChange={(e) => setDifficultyFilter(e.target.value)}>
                                            <option value="ALL">Toutes</option>
                                            <option value="L1">L1 (Débutant)</option>
                                            <option value="L2">L2</option>
                                            <option value="L3">L3</option>
                                            <option value="M1">M1</option>
                                            <option value="M2">M2 (Expert)</option>
                                        </select>
                                    </div>
                                </div>
                            </div>
                        </div>

                        {/* Tri */}
                        <div className="column is-3">
                            <div className="field">
                                <label className="label is-small has-text-white">Trier par</label>
                                <div className="control">
                                    <div className="select is-fullwidth">
                                        <select value={sortOption} onChange={(e) => setSortOption(e.target.value)}>
                                            <option value="DATE_DESC">Plus récents</option>
                                            <option value="DATE_ASC">Plus anciens</option>
                                            <option value="DIFF_ASC">Facile → Difficile</option>
                                            <option value="DIFF_DESC">Difficile → Facile</option>
                                        </select>
                                    </div>
                                </div>
                            </div>
                        </div>
                    </div>
                </div>

                {/* GRILLE DES EXERCICES */}
                <div className="columns is-multiline">
                    {filteredExercises.length === 0 ? (
                        <div className="column is-12">
                            <div className="notification is-warning is-light has-text-centered">
                                Aucun exercice ne correspond à votre recherche.
                            </div>
                        </div>
                    ) : (
                        filteredExercises.map(ex => {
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
                                            <p className="card-header-title is-justify-content-space-between">
                                                <span>{ex.title}</span>
                                                {/* Badge Validé */}
                                                {isSolved && <span className="tag is-success"><span className="icon is-small mr-1"><i className="fas fa-check"></i></span>Validé</span>}
                                                {/* Badge Brouillon (Prof) */}
                                                {!ex.published && <span className="tag is-warning">Brouillon</span>}
                                            </p>
                                        </header>
                                        <div className="card-content" style={{ flex: 1 }}>

                                            {/* Tags Difficulté & Langage */}
                                            <div className="tags mb-3">
                                                <span className={`tag ${getDifficultyColor(ex.difficulty)}`}>{ex.difficulty}</span>
                                                <span className="tag is-info is-light" style={{fontWeight: 'bold'}}>{ex.language}</span>
                                            </div>

                                            {/* Tags Concepts */}
                                            {ex.concepts && ex.concepts.length > 0 && (
                                                <div className="tags are-small mb-3">
                                                    {ex.concepts.slice(0, 3).map(c => (
                                                        <span key={c.id} className="tag is-white" style={{border: '1px solid #dbdbdb'}}>
                                                            #{c.name}
                                                        </span>
                                                    ))}
                                                    {ex.concepts.length > 3 && <span className="tag is-white">...</span>}
                                                </div>
                                            )}

                                            <div className="content is-small">{ex.description?.substring(0, 100)}...</div>
                                            <p className="is-size-7 has-text-grey mt-2">Créé le {new Date(ex.createdAt).toLocaleDateString()}</p>
                                        </div>
                                        <footer className="card-footer">
                                            <Link to={currentUser.role === 'TEACHER' ? `/exercise/${ex.id}/edit` : `/exercise/${ex.id}`}
                                                  className="card-footer-item has-text-weight-bold has-text-primary">
                                                {currentUser.role === 'TEACHER' ? "Modifier" : (isSolved ? "Refaire" : "Commencer")}
                                            </Link>
                                        </footer>
                                    </div>
                                </div>
                            );
                        })
                    )}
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