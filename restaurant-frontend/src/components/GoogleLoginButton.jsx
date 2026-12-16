import { useEffect, useRef, useState } from "react";
import { useNavigate } from "react-router-dom";
import api from "../api/axios";
import { errorMessage } from "../api/errors";

// The OAuth client id from the Google Cloud console (see .env.example). It is public, not a secret.
const GOOGLE_CLIENT_ID = import.meta.env.VITE_GOOGLE_CLIENT_ID;
const GIS_SCRIPT = 'script[src^="https://accounts.google.com/gsi/client"]';

// "Continue with Google". Flow:
//  1. Google Identity Services shows the button and, after the user signs in at Google,
//     calls handleCredentialResponse with an ID token (a signed JWT) in response.credential.
//  2. That token goes to our backend (POST /api/auth/google), which checks it with Google's keys.
//  3. The backend answers with OUR login cookie (HttpOnly), exactly like the password login.
// The Google token is used once and is not stored anywhere in the browser.
export default function GoogleLoginButton() {
  const buttonRef = useRef(null);
  const navigate = useNavigate();
  const [error, setError] = useState("");

  useEffect(() => {
    if (!GOOGLE_CLIENT_ID) return;
    let cancelled = false;

    async function handleCredentialResponse(response) {
      setError("");
      try {
        // response.credential is the Google ID token. It is deliberately NOT logged.
        await api.post("/api/auth/google", { credential: response.credential });
        navigate("/restaurant"); // redirect after login
      } catch (err) {
        if (err.response?.status === 401) {
          setError("Google login failed. Please try again or use your username and password.");
        } else {
          setError(errorMessage(err, "Google login failed. Please try again."));
        }
      }
    }

    function showButton() {
      if (cancelled || !buttonRef.current) return;

      window.google.accounts.id.initialize({
        client_id: GOOGLE_CLIENT_ID,
        callback: handleCredentialResponse,
      });

      buttonRef.current.replaceChildren(); // never two buttons (React StrictMode runs effects twice)
      window.google.accounts.id.renderButton(buttonRef.current, {
        theme: "outline",
        size: "large",
        text: "continue_with",
        shape: "rectangular",
        width: 240,
      });
    }

    if (window.google?.accounts?.id) {
      showButton();
      return () => {
        cancelled = true;
      };
    }

    // The Google script is loaded with async/defer, so it may not be ready when this page
    // appears. Wait for it instead of silently showing no button.
    const script = document.querySelector(GIS_SCRIPT);
    script?.addEventListener("load", showButton);
    return () => {
      cancelled = true;
      script?.removeEventListener("load", showButton);
    };
  }, [navigate]);

  if (!GOOGLE_CLIENT_ID) {
    return <p className="muted">Google login is not configured (set VITE_GOOGLE_CLIENT_ID).</p>;
  }

  return (
    <div>
      <div ref={buttonRef}></div>
      {error && <div className="error" role="alert">{error}</div>}
    </div>
  );
}
