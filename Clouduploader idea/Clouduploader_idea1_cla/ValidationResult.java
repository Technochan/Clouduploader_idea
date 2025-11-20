package Claud idea;


import org.json.JSONArray;
import org.json.JSONObject;
import java.util.ArrayList;
import java.util.List;

/**
 * Holds validation results with error tracking.
 */
public class ValidationResult {
    
    private final List<ValidationError> errors = new ArrayList<>();
    
    public void addError(String code, String message) {
        errors.add(new ValidationError(code, message));
    }
    
    public boolean isValid() {
        return errors.isEmpty();
    }
    
    public List<ValidationError> getErrors() {
        return new ArrayList<>(errors);
    }
    
    public JSONArray toJSON() {
        JSONArray arr = new JSONArray();
        for (ValidationError error : errors) {
            arr.put(error.toJSON());
        }
        return arr;
    }
    
    public static class ValidationError {
        private final String code;
        private final String message;
        
        public ValidationError(String code, String message) {
            this.code = code;
            this.message = message;
        }
        
        public String getCode() { return code; }
        public String getMessage() { return message; }
        
        public JSONObject toJSON() {
            JSONObject obj = new JSONObject();
            obj.put("code", code);
            obj.put("message", message);
            return obj;
        }
    }
}
