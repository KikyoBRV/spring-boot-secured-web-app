import { useState } from "react";
import { Link, useLocation, useNavigate } from "react-router-dom";
import api from "../api/axios";
import { errorMessage } from "../api/errors";
import GoogleLoginButton from "../components/GoogleLoginButton";

export default function Login() {
  const [username, setUsername] = useState("");
  const [password, setPassword] = useState("");
  const [error, setError] = useState("");
  const [loading, setLoading] = useState(false);
  const navigate = useNavigate();
  const location = useLocation();

  async function handleLogin(e) {
    e.preventDefault();
    setError("");
    setLoading(true);

    try {
      // The response carries no token: the server puts it in an HttpOnly cookie.
      await api.post("/api/auth/login", { username, password });
      navigate("/restaurant"); // redirect after login
    } catch (err) {
      if (err.response?.status === 401) {
        // The same generic message whichever of the two was wrong
        setError("Invalid username or password.");
      } else {
        setError(errorMessage(err, "Login failed. Please try again."));
      }
    } finally {
      setLoading(false);
    }
  }

  return (
    <div className="page narrow">
      <h1>Login</h1>

      {location.state?.message && <p className="notice">{location.state.message}</p>}

      <form onSubmit={handleLogin}>
        <input
          type="text"
          placeholder="Username"
          autoComplete="username"
          value={username}
          onChange={(e) => setUsername(e.target.value)}
          required
        />

        <input
          type="password"
          placeholder="Password"
          autoComplete="current-password"
          value={password}
          onChange={(e) => setPassword(e.target.value)}
          required
        />

        <button type="submit" disabled={loading}>
          {loading ? "Logging in…" : "Login"}
        </button>

        {error && <div className="error" role="alert">{error}</div>}
      </form>

      <h2>Google Login</h2>
      <GoogleLoginButton />

      <p>
        No account yet? <Link to="/register">Register here</Link>
      </p>
    </div>
  );
}
