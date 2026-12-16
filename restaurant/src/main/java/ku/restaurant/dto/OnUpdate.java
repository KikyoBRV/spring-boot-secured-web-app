package ku.restaurant.dto;

import jakarta.validation.groups.Default;

// Validation group for PUT requests. It extends Default, so on an update
// every normal constraint is checked plus the ones marked with this group
// (for example "the id is mandatory", which a create request does not need).
public interface OnUpdate extends Default {
}
