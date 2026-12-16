import { useEffect, useState } from "react";
import { Link, useNavigate } from "react-router-dom";
import api from "../api/axios";
import { errorMessage } from "../api/errors";
import useCurrentUser from "../hooks/useCurrentUser";

const PAGE_SIZE = 10;

export default function Restaurant() {
  // 1. Validate that the user is logged in (GET /api/auth/me), otherwise go to /login
  const { user, loading: userLoading } = useCurrentUser();

  const [offset, setOffset] = useState(0); // page number, starting at 0
  // The API answers with a page: { content: [...], page: { number, totalPages, totalElements } }
  const [pageData, setPageData] = useState(null);
  const [error, setError] = useState("");
  const navigate = useNavigate();

  // 2. Fetch one page of restaurants (Lab 6 pagination)
  useEffect(() => {
    if (!user) return;
    let cancelled = false;

    api
      .get("/api/restaurants", { params: { offset, pageSize: PAGE_SIZE } })
      .then((res) => {
        if (cancelled) return;
        setPageData(res.data);
        setError("");
      })
      .catch((err) => {
        if (cancelled) return;
        if (err.response?.status === 401) {
          navigate("/login"); // the login expired
        } else {
          setError(errorMessage(err, "Could not load the restaurants."));
        }
      });

    return () => {
      cancelled = true;
    };
  }, [user, offset, navigate]);

  async function handleLogout() {
    try {
      // The server stops accepting the token and tells the browser to delete the cookie
      await api.post("/api/auth/logout");
    } catch {
      // Even if this fails, leave the page
    }
    navigate("/login");
  }

  if (userLoading || !user) {
    return <div className="page">Loading...</div>;
  }

  const restaurants = pageData?.content ?? [];
  const totalPages = pageData?.page.totalPages ?? 0;
  const isAdmin = user.role === "ROLE_ADMIN";

  return (
    <div className="page">
      <h1>Restaurant List</h1>
      <p>
        Welcome, <strong>{user.username}</strong>{" "}
        <span className="badge">{isAdmin ? "Admin" : "User"}</span>
      </p>

      <div className="menu">
        {/* Different menu for admins (Lab 8 homework). Hiding the link is only a convenience:
            the server refuses POST /api/restaurants for everyone who is not an admin. */}
        {isAdmin && <Link to="/restaurant/add">Add restaurant</Link>}
        <button type="button" onClick={handleLogout}>
          Logout
        </button>
      </div>

      {error && <div className="error" role="alert">{error}</div>}

      <table>
        <thead>
          <tr>
            <th>Name</th>
            <th>Rating</th>
            <th>Location</th>
          </tr>
        </thead>
        <tbody>
          {restaurants.map((r) => (
            <tr key={r.id}>
              <td>{r.name}</td>
              <td>{r.rating}</td>
              <td>{r.location}</td>
            </tr>
          ))}
          {pageData && restaurants.length === 0 && (
            <tr>
              <td colSpan={3}>No restaurants yet.</td>
            </tr>
          )}
        </tbody>
      </table>

      {totalPages > 1 && (
        <div className="pager">
          <button type="button" onClick={() => setOffset(offset - 1)} disabled={offset === 0}>
            Previous
          </button>
          <span>
            Page {offset + 1} of {totalPages}
          </span>
          <button
            type="button"
            onClick={() => setOffset(offset + 1)}
            disabled={offset + 1 >= totalPages}
          >
            Next
          </button>
        </div>
      )}
    </div>
  );
}
