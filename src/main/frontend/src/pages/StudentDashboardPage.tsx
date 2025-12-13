import { useState, useEffect } from 'react';
import { useNavigate } from 'react-router-dom';
import { useUser } from '../context/UserContext';
import {
    Chart as ChartJS,
    ArcElement,
    Tooltip,
    Legend,
    CategoryScale,
    LinearScale,
    BarElement,
    Title
} from 'chart.js';
import { Doughnut, Bar } from 'react-chartjs-2';

// Enregistrement des composants Chart.js
ChartJS.register(ArcElement, CategoryScale, LinearScale, BarElement, Tooltip, Legend, Title);

interface StudentStats {
    totalSubmissions: number;
    exercisesCompleted: number;
    totalExercises: number;
    completionRate: number;
    averageAttempts: number;
    currentStreak: number;
    totalHints: number;
    successByDifficulty: Record<string, number>;
    successByLanguage: Record<string, number>;
}

export function StudentDashboardPage() {
    const { currentUser } = useUser();
    const navigate = useNavigate();

    const [stats, setStats] = useState<StudentStats | null>(null);
    const [loading, setLoading] = useState(true);
    const [error, setError] = useState<string | null>(null);

    useEffect(() => {
        if (!currentUser) return;

        fetch(`/api/stats/student/${currentUser.id}`)
            .then(res => {
                if (!res.ok) throw new Error("Impossible de récupérer les statistiques.");
                return res.json();
            })
            .then((data: StudentStats) => {
                setStats(data);
                setLoading(false);
            })
            .catch(err => {
                console.error(err);
                setError("Erreur de chargement des données.");
                setLoading(false);
            });
    }, [currentUser]);

    if (!currentUser) {
        return (
            <section className="section">
                <div className="notification is-warning">
                    Vous devez être connecté pour voir vos statistiques.
                    <button className="button is-small ml-3" onClick={() => navigate('/login')}>Se connecter</button>
                </div>
            </section>
        );
    }

    if (loading) {
        return (
            <section className="section">
                <div className="container has-text-centered">
                    <span className="icon is-large"><i className="fas fa-spinner fa-pulse fa-3x"></i></span>
                    <p className="mt-2">Calcul de vos statistiques...</p>
                </div>
            </section>
        );
    }

    if (error || !stats) {
        return (
            <section className="section">
                <div className="notification is-danger">
                    {error || "Données indisponibles."}
                </div>
            </section>
        );
    }

    // --- CONFIGURATION DES GRAPHIQUES ---

    const difficultyData = {
        labels: Object.keys(stats.successByDifficulty),
        datasets: [{
            data: Object.values(stats.successByDifficulty),
            backgroundColor: ['#48c774', '#ffdd57', '#f14668', '#3298dc'],
            borderWidth: 1,
        }],
    };

    const languageData = {
        labels: Object.keys(stats.successByLanguage),
        datasets: [{
            label: 'Exercices Validés',
            data: Object.values(stats.successByLanguage),
            backgroundColor: '#3298dc',
            borderRadius: 4,
        }],
    };

    return (
        <section className="section">
            <div className="container">

                {/* En-tête */}
                <div className="level mb-5">
                    <div className="level-left">
                        <div>
                            <h1 className="title">Tableau de Bord</h1>
                            <h2 className="subtitle is-6">Bonjour, <strong>{currentUser.firstName}</strong> ! Voici votre progression.</h2>
                        </div>
                    </div>
                    <div className="level-right">
                        <button className="button is-white" onClick={() => navigate('/')}>
                            <span>Retour aux exercices</span>
                        </button>
                    </div>
                </div>

                {/* --- LIGNE 1 : KPIs GÉNÉRAUX (3 Colonnes) --- */}
                <div className="columns is-multiline mb-4">
                    {/* Taux de réussite */}
                    <div className="column is-4">
                        <div className="box h-100 has-text-centered">
                             <span className="icon is-large has-text-primary mb-2">
                                <i className="fas fa-trophy fa-2x"></i>
                             </span>
                            <p className="heading mt-2">Progression Globale</p>
                            <p className={`title is-1 ${stats.completionRate >= 50 ? 'has-text-success' : 'has-text-warning'}`}>
                                {stats.completionRate}%
                            </p>
                            <progress
                                className={`progress ${stats.completionRate >= 50 ? 'is-success' : 'is-warning'}`}
                                value={stats.completionRate}
                                max="100">
                            </progress>
                        </div>
                    </div>

                    {/* Exercices complétés */}
                    <div className="column is-4">
                        <div className="box h-100 has-text-centered">
                           <span className="icon is-large has-text-info mb-2">
                            <i className="fas fa-check-circle fa-2x"></i>
                          </span>
                            <p className="heading mt-2">Exercices Validés</p>
                            <p className="title is-1 has-text-info">
                                {stats.exercisesCompleted}
                                <span className="is-size-4 has-text-grey-light"> / {stats.totalExercises}</span>
                            </p>
                            <p className="is-size-7 has-text-grey">Exercices uniques terminés</p>
                        </div>
                    </div>

                    {/* Total Soumissions */}
                    <div className="column is-4">
                        <div className="box h-100 has-text-centered">
                           <span className="icon is-large has-text-grey mb-2">
                            <i className="fas fa-code fa-2x"></i>
                          </span>
                            <p className="heading mt-2">Activité Totale</p>
                            <p className="title is-1 has-text-dark">
                                {stats.totalSubmissions}
                            </p>
                            <p className="is-size-7 has-text-grey">Tentatives de code envoyées</p>
                        </div>
                    </div>
                </div>

                {/* --- LIGNE 2 : KPIs COMPORTEMENTAUX (2 Colonnes centrées) --- */}
                <div className="columns is-centered mb-6">
                    {/* Persévérance */}
                    <div className="column is-5">
                        <div className="box h-100 has-text-centered" style={{ borderTop: '4px solid #ffdd57' }}>
                           <span className="icon is-large has-text-warning mb-2">
                            <i className="fas fa-hammer fa-2x"></i>
                          </span>
                            <p className="heading mt-2">Persévérance</p>
                            <p className="title is-1 has-text-dark">
                                {stats.averageAttempts}
                            </p>
                            <p className="is-size-7 has-text-grey">Essais moyens pour réussir un exercice</p>
                        </div>
                    </div>

                    {/* Série actuelle */}
                    <div className="column is-5">
                        <div className="box h-100 has-text-centered" style={{ borderTop: '4px solid #f14668' }}>
                           <span className="icon is-large has-text-danger mb-2">
                            <i className="fas fa-fire fa-2x"></i>
                          </span>
                            <p className="heading mt-2">Série actuelle</p>
                            <p className="title is-1 has-text-danger">
                                {stats.currentStreak} <span className="is-size-4">jours</span>
                            </p>
                            <p className="is-size-7 has-text-grey">de code consécutifs</p>
                        </div>
                    </div>

                    {/* --- INDICES UTILISÉS --- */}
                    <div className="column is-4">
                        <div className="box h-100 has-text-centered" style={{ borderTop: '4px solid #ffdd57' }}>
                           <span className="icon is-large has-text-warning mb-2">
                            <i className="fas fa-lightbulb fa-2x"></i>
                          </span>
                            <p className="heading mt-2">Indices demandés</p>
                            <p className="title is-1 has-text-dark">
                                {stats.totalHints}
                            </p>
                            <p className="is-size-7 has-text-grey">Total d'aides IA utilisées</p>
                        </div>
                    </div>
                </div>

                {/* --- LIGNE 3 : GRAPHIQUES VISUELS --- */}
                <div className="columns">

                    {/* Graphique Difficulté (Donut) */}
                    <div className="column is-6">
                        <div className="card h-100">
                            <header className="card-header">
                                <p className="card-header-title">
                                    <span className="icon mr-2"><i className="fas fa-chart-pie"></i></span>
                                    Réussite par Difficulté
                                </p>
                            </header>
                            <div className="card-content">
                                <div style={{ height: '300px', position: 'relative', display:'flex', justifyContent:'center' }}>
                                    {Object.keys(stats.successByDifficulty).length > 0 ? (
                                        <Doughnut
                                            data={difficultyData}
                                            options={{ maintainAspectRatio: false }}
                                        />
                                    ) : (
                                        <div className="is-flex is-align-items-center has-text-grey-light">
                                            Pas encore de données.
                                        </div>
                                    )}
                                </div>
                            </div>
                        </div>
                    </div>

                    {/* Graphique Langage (Barres) */}
                    <div className="column is-6">
                        <div className="card h-100">
                            <header className="card-header">
                                <p className="card-header-title">
                                    <span className="icon mr-2"><i className="fas fa-chart-bar"></i></span>
                                    Réussite par Langage
                                </p>
                            </header>
                            <div className="card-content">
                                <div style={{ height: '300px', position: 'relative' }}>
                                    {Object.keys(stats.successByLanguage).length > 0 ? (
                                        <Bar
                                            data={languageData}
                                            options={{
                                                maintainAspectRatio: false,
                                                responsive: true,
                                                scales: { y: { beginAtZero: true, ticks: { stepSize: 1 } } }
                                            }}
                                        />
                                    ) : (
                                        <div className="is-flex is-align-items-center justify-content-center h-100 has-text-grey-light">
                                            Pas encore de données.
                                        </div>
                                    )}
                                </div>
                            </div>
                        </div>
                    </div>

                </div>
            </div>
        </section>
    );
}