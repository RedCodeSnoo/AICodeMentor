import { useState } from "react";
import { Link } from "react-router-dom";

export function RegisterPage() {
  const [email, setEmail] = useState("");
  const [firstName, setFirstName] = useState("");
  const [lastName, setLastName] = useState("");
  const [role, setRole] = useState("STUDENT");
  const [error, setError] = useState<string | null>(null);
  const [success, setSuccess] = useState<string | null>(null);

  const handleSubmit = async (e: React.FormEvent) => {
    e.preventDefault();
    setError(null);
    setSuccess(null);

    try {
      const response = await fetch("/api/users", {
        method: "POST",
        headers: { "Content-Type": "application/json" },
        body: JSON.stringify({
          email,
          firstName,
          lastName,
          role,
        }),
      });

      if (!response.ok) {
        // CORRECTION ICI : On lit le message JSON du backend
        const errorData = await response.json().catch(() => null);
        throw new Error(errorData?.message || "Erreur lors de la création du compte");
      }

      setSuccess("Compte créé avec succès !");
      setEmail("");
      setFirstName("");
      setLastName("");
      setRole("STUDENT");

    } catch (err) {
      if (err instanceof Error) setError(err.message);
    }
  };

  return (
    <section className="section">
      <div className="container">
        <h1 className="title">Créer un compte</h1>

        <form onSubmit={handleSubmit}>
          <div className="field">
            <label className="label">Email</label>
            <input className="input" type="email" value={email} onChange={(e) => setEmail(e.target.value)} required />
          </div>

          <div className="field">
            <label className="label">Prénom</label>
            <input className="input" value={firstName} onChange={(e) => setFirstName(e.target.value)} required />
          </div>

          <div className="field">
            <label className="label">Nom</label>
            <input className="input" value={lastName} onChange={(e) => setLastName(e.target.value)} required />
          </div>

          <div className="field">
            <label className="label">Rôle</label>
            <div className="select">
              <select value={role} onChange={(e) => setRole(e.target.value)}>
                <option value="STUDENT">Étudiant</option>
                <option value="TEACHER">Enseignant</option>
              </select>
            </div>
          </div>

          <button className="button is-primary mt-4">Créer</button>

          {error && <div className="notification is-danger mt-4">{error}</div>}
          {success && <div className="notification is-success mt-4">{success}</div>}
        </form>
        <div className="has-text-centered mt-3">
          <Link to="/login" className="button is-link is-light">
            Retour à la page de connexion
          </Link>
        </div>
      </div>
    </section>
  );
}