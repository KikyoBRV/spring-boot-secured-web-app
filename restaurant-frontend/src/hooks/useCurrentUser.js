import { useEffect, useState } from "react";
import { useNavigate } from "react-router-dom";
import api from "../api/axios";

// Asks the API who is logged in. JavaScript cannot read the HttpOnly login cookie, so the
// server looks at it for us (GET /api/auth/me) and answers { username, role }.
// When nobody is logged in (no cookie, expired, logged out) the visitor is sent to /login.
//
// This is only for showing the right screen. The server checks the login and the role again
// on every request, so hiding a button here is a convenience, never a security control.
export default function useCurrentUser() {
  const [user, setUser] = useState(null);
  const [loading, setLoading] = useState(true);
  const navigate = useNavigate();

  useEffect(() => {
    let cancelled = false;

    api
      .get("/api/auth/me")
      .then((res) => {
        if (!cancelled) setUser(res.data);
      })
      .catch(() => {
        if (!cancelled) navigate("/login");
      })
      .finally(() => {
        if (!cancelled) setLoading(false);
      });

    return () => {
      cancelled = true;
    };
  }, [navigate]);

  return { user, loading };
}
