# restaurant-frontend

React + Vite frontend for the restaurant API (Lab 8). See the main [README](../README.md#lab-8-cookie-based-login-https-and-the-react-frontend)
for how it fits together and why.

```bash
npm install
npm run dev      # https://localhost:3001
npm run lint     # oxlint
npm run build
```

- Start the Spring Boot API first (`https://localhost:8443`) and create its mkcert certificate (main README, "Running the backend").
- The port is fixed at 3001 because the API only allows that origin (`app.cors.allowed-origins`).
- The login token lives in an HttpOnly cookie that this code cannot read. `src/api/axios.js` sends it with `withCredentials: true`.
- To point at another API address, copy `.env.example` to `.env.local` and change `VITE_API_URL`.

Pages: `/login`, `/register`, `/restaurant` (list, paging, logout), `/restaurant/add` (admins only).
