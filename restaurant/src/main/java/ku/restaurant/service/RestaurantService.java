package ku.restaurant.service;

import jakarta.persistence.EntityExistsException;
import jakarta.persistence.EntityNotFoundException;
import ku.restaurant.dto.RestaurantRequest;
import ku.restaurant.entity.Restaurant;
import ku.restaurant.repository.RestaurantRepository;
import ku.restaurant.util.LogSanitizer;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.PageRequest;
import org.springframework.security.core.Authentication;
import org.springframework.security.core.context.SecurityContextHolder;
import org.springframework.stereotype.Service;

import java.time.Instant;
import java.util.List;
import java.util.UUID;

@Service
public class RestaurantService {

    Logger logger = LoggerFactory.getLogger(RestaurantService.class);

    private RestaurantRepository repository;

    @Autowired
    public RestaurantService(RestaurantRepository repository) {
        this.repository = repository;
    }

    // One page of restaurants instead of all of them, so the API can never be
    // asked to return an unbounded number of objects.
    public Page<Restaurant> getRestaurantsPage(PageRequest pageRequest) {
        return repository.findAll(pageRequest);
    }

    public Restaurant create(RestaurantRequest request) {
        if (repository.existsByName(request.getName()))
            throw new EntityExistsException("Restaurant name already exists");

        // Copy only the fields we allow from the DTO into the entity
        // (prevents mass assignment of id / createdAt)
        Restaurant restaurant = new Restaurant();
        restaurant.setName(request.getName());
        restaurant.setRating(request.getRating());
        restaurant.setLocation(request.getLocation());

        restaurant.setCreatedAt(Instant.now());
        Restaurant record = repository.save(restaurant);
        logger.info("Restaurant created: id={} name='{}' by {}",
                    record.getId(), LogSanitizer.clean(record.getName()), currentUser());
        return record;
    }

    public Restaurant getRestaurantById(UUID id) {
        return repository.findById(id).orElseThrow(() ->
                new EntityNotFoundException("Restaurant not found"));
    }

    public Restaurant update(RestaurantRequest requestBody) {
        UUID id = requestBody.getId();
        Restaurant record = getRestaurantById(id);

        // The name is unique, so it may only change to a name nobody else uses
        if (!record.getName().equals(requestBody.getName())
                && repository.existsByName(requestBody.getName()))
            throw new EntityExistsException("Restaurant name already exists");

        record.setName(requestBody.getName());
        record.setRating(requestBody.getRating());
        record.setLocation(requestBody.getLocation());

        record = repository.save(record);
        logger.info("Restaurant updated: id={} name='{}' by {}",
                    record.getId(), LogSanitizer.clean(record.getName()), currentUser());
        return record;
    }

    public Restaurant delete(UUID id) {
        Restaurant record = getRestaurantById(id);
        repository.deleteById(id);
        logger.info("Restaurant deleted: id={} name='{}' by {}",
                    record.getId(), LogSanitizer.clean(record.getName()), currentUser());
        return record;
    }

    // Who is doing this? (the username of the logged-in caller, for the audit log)
    private String currentUser() {
        Authentication authentication =
                SecurityContextHolder.getContext().getAuthentication();
        return authentication == null ? "unknown"
                                      : LogSanitizer.clean(authentication.getName());
    }

    public Restaurant getRestaurantByName(String name) {
        return repository.findByName(name).orElseThrow(() ->
                new EntityNotFoundException("Restaurant not found"));
    }

    public List<Restaurant> getRestaurantByLocation(String location) {
        return repository.findByLocation(location);
    }
}
