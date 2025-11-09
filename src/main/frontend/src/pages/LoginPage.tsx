import { useState, useEffect } from 'react';
import { useUser } from '../context/UserContext';
import { Navigate } from 'react-router-dom';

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
              <div className="list is-hoverable">
                {users.map(user => (
                  <a className="list-item" key={user.id} onClick={() => login(user)}>
                    Se connecter en tant que : <strong>{user.email}</strong> ({user.role})
                  </a>
                ))}
              </div>
            </div>
          </div>
        </div>
      </div>
    </section>
  );
}