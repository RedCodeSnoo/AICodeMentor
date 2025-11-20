import { useState, useEffect } from 'react';
import { useUser } from '../context/UserContext';
import { Navigate } from 'react-router-dom';
import { Link } from "react-router-dom";

interface User {
  id: number;
  email: string;
  role: 'TEACHER' | 'STUDENT';
}

export function LoginPage() {
  const { currentUser, login } = useUser();

  const [users, setUsers] = useState<User[]>([]);
  const [error, setError] = useState<string | null>(null);

  useEffect(() => {
    fetch('/api/users')
      .then(res => {
        if (!res.ok) throw new Error("Impossible de charger les utilisateurs depuis l'API");
        return res.json();
      })
      .then(data => setUsers(data))
      .catch(err => setError(err.message));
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
              {!error && users.length === 0 && <p>Chargement des utilisateurs...</p>}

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
                      <strong>{user.email}</strong>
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