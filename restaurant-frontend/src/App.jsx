import { BrowserRouter, Navigate, Route, Routes } from "react-router-dom";
import Login from "./pages/Login";
import Register from "./pages/Register";
import Restaurant from "./pages/Restaurant";
import RestaurantAdd from "./pages/RestaurantAdd";

export default function App() {
  return (
    <BrowserRouter>
      <Routes>
        <Route path="/login" element={<Login />} />
        <Route path="/register" element={<Register />} />
        <Route path="/restaurant" element={<Restaurant />} />
        <Route path="/restaurant/add" element={<RestaurantAdd />} />
        {/* Anything else goes to the list, which sends visitors who are not logged in to /login */}
        <Route path="*" element={<Navigate to="/restaurant" replace />} />
      </Routes>
    </BrowserRouter>
  );
}
