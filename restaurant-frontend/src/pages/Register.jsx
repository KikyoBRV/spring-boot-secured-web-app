import { useState } from "react";
import { Link, useNavigate } from "react-router-dom";
import api from "../api/axios";
import { errorMessage } from "../api/errors";

export default function Register() {
  const [username, setUsername] = useState("");
  const [password, setPassword] = useState("");
  const [name, setName] = useState("");
  const [error, setError] = useState("");
  const [loading, setLoading] = useState(false);

  const navigate = useNavigate();

  async function handleSignup(e) {
    e.preventDefault();
    setError("");
    setLoading(true);

    try {
      await api.post("/api/auth/signup", { username, password, name });

      // After successful signup → redirect to the login page
      navigate("/login", { state: { message: "Account created. Please log in." } });
    } catch (err) {
      // The server validates everything again (the attributes below are only a convenience)
      // and says what is wrong: for example "Username is already taken".
      setError(errorMessage(err, "Signup failed. Please check your details and try again."));
    } finally {
      setLoading(false);
    }
  }

  return (
    <div className="page narrow">
      <h1>Create Account</h1>

      <form onSubmit={handleSignup}>
        <input
          type="text"
          placeholder="Full Name (letters only)"
          autoComplete="name"
          pattern="[A-Za-z]+"
          title="Letters only"
          maxLength={100}
          value={name}
          onChange={(e) => setName(e.target.value)}
          required
        />

        <input
          type="text"
          placeholder="Username (at least 4 characters)"
          autoComplete="username"
          pattern="[A-Za-z0-9._\-]+"
          title="Letters, digits, dots, underscores and hyphens only (no @)"
          minLength={4}
          maxLength={50}
          value={username}
          onChange={(e) => setUsername(e.target.value)}
          required
        />

        <input
          type="password"
          placeholder="Password (at least 8 characters)"
          autoComplete="new-password"
          minLength={8}
          maxLength={128}
          value={password}
          onChange={(e) => setPassword(e.target.value)}
          required
        />

        <button type="submit" disabled={loading}>
          {loading ? "Signing up…" : "Register"}
        </button>

        {error && <div className="error" role="alert">{error}</div>}
      </form>

      <p>
        Already have an account? <Link to="/login">Login here</Link>
      </p>
    </div>
  );
}
