import axios from "axios";

// One axios instance for the whole app.
const api = axios.create({
  // Spring Boot over HTTPS. Override with VITE_API_URL (see .env.example) if the API moves.
  baseURL: import.meta.env.VITE_API_URL ?? "https://localhost:8443",
  // Send (and accept) the HttpOnly login cookie. The browser attaches it by itself: this
  // code never sees the token, so a script injected into the page cannot steal it.
  withCredentials: true,
});

export default api;
