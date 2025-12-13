import { useState, useEffect } from 'react';
import { useUser } from '../context/UserContext';
import { Navigate, Link } from 'react-router-dom';

// Mise à jour de l'interface locale pour qu'elle matche celle du UserContext (et du DTO backend)
interface User {
  id: number;
  email: string;
  firstName: string;
  lastName: string;
  role: 'TEACHER' | 'STUDENT';
  createdAt: string;
}

export function LoginPage() {
  const { currentUser, login } = useUser();

  const [users, setUsers] = useState<User[]>([]);
  const [error, setError] = useState<string | null>(null);
  const [isLoading, setIsLoading] = useState(true);

  useEffect(() => {
    fetch('/api/users')
      .then(res => {
        if (!res.ok) throw new Error("Impossible de charger les utilisateurs depuis l'API");
        return res.json();
      })
      .then(data => {
        setUsers(data);
        setIsLoading(false);
      })
      .catch(err => {
        setError(err.message);
        setIsLoading(false);
      });
  }, []);

  if (currentUser) {
    return <Navigate to="/" replace />;
  }

  return (
    <section className="section">
      <div className="container">
        <div className="columns is-centered">
          <div className="column is-half">
            <h1 className="title">Qui êtes-vous ?</h1>
            <div className="box">
              {error && <div className="notification is-danger">{error}</div>}

              {/* Loader */}
              {isLoading && (
                <div className="has-text-centered p-4">
                  <span className="icon is-large">
                    <i className="fas fa-spinner fa-pulse fa-2x"></i>
                  </span>
                  <p>Chargement des utilisateurs...</p>
                </div>
              )}

              {/* Message liste vide */}
              {!isLoading && !error && users.length === 0 && (
                <div className="notification is-warning is-light">
                  Aucun utilisateur trouvé. Vous pouvez créer le premier compte ci-dessous.
                </div>
              )}

              {/* Liste des utilisateurs */}
              <div className="buttons is-flex is-flex-direction-column">
                {users.map(user => (
                  <button
                    key={user.id}
                    className="button is-fullwidth is-medium mb-3"
                    onClick={() => login(user)}
                  >
                    <span className="icon">
                      <i className={`fas ${user.role === 'TEACHER' ? 'fa-chalkboard-teacher' : 'fa-user-graduate'}`}></i>
                    </span>
                    <span>
                      {/* Affichage amélioré avec Prénom Nom */}
                      <strong>{user.firstName} {user.lastName}</strong>
                      <span className="is-size-7 ml-2 has-text-grey">({user.email})</span>

                      <span className={`tag ml-2 ${user.role === 'TEACHER' ? 'is-info' : 'is-success'}`}>
                        {user.role === 'TEACHER' ? 'Enseignant' : 'Étudiant'}
                      </span>
                    </span>
                  </button>
                ))}
              </div>
              <div className="has-text-centered mt-4">
                <Link to="/register" className="button is-link is-light">
                  Créer un compte
                </Link>
              </div>
            </div>
          </div>
        </div>
      </div>
    </section>
  );
}