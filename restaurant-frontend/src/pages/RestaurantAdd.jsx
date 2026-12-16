import { useState } from "react";
import { Link, Navigate, useNavigate } from "react-router-dom";
import api from "../api/axios";
import { errorMessage } from "../api/errors";
import useCurrentUser from "../hooks/useCurrentUser";

export default function RestaurantAdd() {
  const { user, loading: userLoading } = useCurrentUser();

  const [name, setName] = useState("");
  const [rating, setRating] = useState("");
  const [location, setLocation] = useState("");

  const [error, setError] = useState("");
  const [loading, setLoading] = useState(false);
  const navigate = useNavigate();

  async function handleRestaurantAdd(e) {
    e.preventDefault();
    setError("");
    setLoading(true);

    try {
      await api.post("/api/restaurants", {
        name,
        rating: Number(rating),
        location,
      });

      // After a successful add → back to the list
      navigate("/restaurant");
    } catch (err) {
      if (err.response?.status === 403) {
        setError("You are not allowed to add restaurants.");
      } else {
        // The server's messages, for example "Rating cannot exceed 5"
        setError(errorMessage(err, "Adding a restaurant failed. Please try again."));
      }
    } finally {
      setLoading(false);
    }
  }

  if (userLoading || !user) {
    return <div className="page">Loading...</div>;
  }

  // Only admins add restaurants. This just saves normal users from a form that cannot work;
  // the server enforces the rule (403) no matter what this page does.
  if (user.role !== "ROLE_ADMIN") {
    return <Navigate to="/restaurant" replace />;
  }

  return (
    <div className="page narrow">
      <h1>Add Restaurant</h1>

      <form onSubmit={handleRestaurantAdd}>
        <input
          type="text"
          placeholder="Name"
          maxLength={255}
          value={name}
          onChange={(e) => setName(e.target.value)}
          required
        />

        <input
          type="number"
          placeholder="Rating (1 - 5)"
          min={1}
          max={5}
          step="any"
          value={rating}
          onChange={(e) => setRating(e.target.value)}
          required
        />

        <input
          type="text"
          placeholder="Location"
          maxLength={255}
          value={location}
          onChange={(e) => setLocation(e.target.value)}
          required
        />

        <button type="submit" disabled={loading}>
          {loading ? "Adding Restaurant…" : "Add Restaurant"}
        </button>

        {error && <div className="error" role="alert">{error}</div>}
      </form>

      <p>
        <Link to="/restaurant">Back to the list</Link>
      </p>
    </div>
  );
}
