package ku.restaurant.dto;

import java.util.UUID;

// DTO (Data Transfer Object): only the attributes a client is allowed to send.
// No JPA annotations here - this object is never stored in the database.
public class RestaurantRequest {

    private UUID id;
    private String name;
    private double rating;
    private String location;

    public UUID getId() {
        return id;
    }

    public void setId(UUID id) {
        this.id = id;
    }

    public String getName() {
        return name;
    }

    public void setName(String name) {
        this.name = name;
    }

    public double getRating() {
        return rating;
    }

    public void setRating(double rating) {
        this.rating = rating;
    }

    public String getLocation() {
        return location;
    }

    public void setLocation(String location) {
        this.location = location;
    }
}
