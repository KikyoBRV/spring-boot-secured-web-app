package ku.restaurant.controller;

import jakarta.validation.Valid;
import jakarta.validation.constraints.Max;
import jakarta.validation.constraints.Min;
import jakarta.validation.constraints.Pattern;
import ku.restaurant.dto.OnUpdate;
import ku.restaurant.dto.RestaurantRequest;
import ku.restaurant.entity.Restaurant;
import ku.restaurant.service.RestaurantService;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.PageRequest;
import org.springframework.data.domain.Sort;
import org.springframework.validation.annotation.Validated;
import org.springframework.web.bind.annotation.*;

import java.util.List;
import java.util.UUID;

@RestController
@RequestMapping("/api")
public class RestaurantController {

    private static final int MAX_PAGE_SIZE = 100;
    // offset x pageSize must fit in an int (the database layer cannot skip more rows than
    // that), and skipping millions of rows is slow, so a sane upper limit is enforced.
    private static final int MAX_OFFSET = 1_000_000;
    private static final String SORTABLE_FIELDS = "name|rating|location|createdAt";

    private RestaurantService service;

    @Autowired
    public RestaurantController(RestaurantService service) {
        this.service = service;
    }

    // Pagination (Lab 6). All three parameters are optional:
    //   offset   = the page number, starting at 0 (page 2 is offset=1), at most 1000000
    //   pageSize = how many restaurants per page (1 - 100, default 10)
    //   sortBy   = name | rating | location | createdAt (default name)
    // The values come from the client, so they are checked here (OWASP ASVS 2.2.1):
    // an unchecked pageSize would let a client request millions of rows, and an unchecked
    // sortBy would let it name any field (unknown fields end in a server error).
    @GetMapping("/restaurants")
    public Page<Restaurant> getAllRestaurants(
            @RequestParam(value = "offset", defaultValue = "0")
            @Min(value = 0, message = "Offset must be 0 or more")
            @Max(value = MAX_OFFSET, message = "Offset cannot exceed " + MAX_OFFSET) int offset,

            @RequestParam(value = "pageSize", defaultValue = "10")
            @Min(value = 1, message = "Page size must be at least 1")
            @Max(value = MAX_PAGE_SIZE, message = "Page size cannot exceed " + MAX_PAGE_SIZE) int pageSize,

            @RequestParam(value = "sortBy", defaultValue = "name")
            @Pattern(regexp = SORTABLE_FIELDS,
                     message = "Sort by must be one of: name, rating, location, createdAt") String sortBy) {

        // The id is added as a tie-breaker. Without it, restaurants that share the same
        // rating (or location) could change places between two requests, so a page could
        // repeat or miss a restaurant.
        Sort sort = Sort.by(sortBy).and(Sort.by("id"));

        return service.getRestaurantsPage(PageRequest.of(offset, pageSize, sort));
    }

    @PostMapping("/restaurants")
    public Restaurant create(@Valid @RequestBody RestaurantRequest restaurant) {
        return service.create(restaurant);
    }

    @GetMapping("/restaurants/{id}")
    public Restaurant getRestaurantById(@PathVariable UUID id) {
        return service.getRestaurantById(id);
    }

    // On update the id is mandatory too (validation group OnUpdate)
    @PutMapping("/restaurants")
    public Restaurant update(@Validated(OnUpdate.class) @RequestBody RestaurantRequest restaurant) {
        return service.update(restaurant);
    }

    @DeleteMapping("/restaurants/{id}")
    public Restaurant delete(@PathVariable UUID id) {
        return service.delete(id);
    }

    @GetMapping("/restaurants/name/{name}")
    public Restaurant getRestaurantByName(@PathVariable String name) {
        return service.getRestaurantByName(name);
    }

    @GetMapping("/restaurants/location/{location}")
    public List<Restaurant> getRestaurantByLocation(@PathVariable String location) {
        return service.getRestaurantByLocation(location);
    }
}
