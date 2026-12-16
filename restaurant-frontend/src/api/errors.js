// Turns an error from the API into a short text for the user.
//
// The API answers with either a plain string ("Restaurant name already exists") or, for invalid
// input, an object with one message per field ({"rating": "Rating cannot exceed 5"}).
// React escapes text, so showing these strings is safe.
export function errorMessage(err, fallback) {
  if (!err?.response) {
    // No response at all: the API is down, its certificate is not trusted, or the browser blocked
    // the call because the API does not allow this site (CORS). The browser hides which one.
    return "Cannot reach the server. Check that the API is running, that its certificate is trusted, and that it allows this site (CORS).";
  }

  const data = err.response.data;
  if (typeof data === "string" && data.length > 0 && data.length < 200) {
    return data;
  }
  if (data && typeof data === "object") {
    const messages = Object.values(data).filter((m) => typeof m === "string");
    if (messages.length > 0) {
      return messages.join(". ");
    }
  }
  return fallback;
}
