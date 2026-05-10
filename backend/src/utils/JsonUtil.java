package backend.src.utils;


package backend.src.utils;

import java.util.LinkedHashMap;
import java.util.Map;

public final class JsonUtil {

    private JsonUtil() {}

        public static Map<String, Object> parseObject(String json) {
        if (json == null) {
            throw new IllegalArgumentException("JSON vazio.");
        }

        Parser parser = new Parser(json);
        Object result = parser.parseValue();
        parser.skipWhitespace();

        if (!(result instanceof Map) || !parser.isFinished()) {
            throw new IllegalArgumentException("JSON inválido.");
        }

        @SuppressWarnings("unchecked")
        Map<String, Object> object = (Map<String, Object>) result;

        return object;
    }

    public static String stringify(Object value) {
        if (value == null) return "null";

        if (value instanceof String) {
            return "\"" + escape((String) value) + "\"";
        }

        if (value instanceof Number || value instanceof Boolean) {
            return value.toString();
        }

        if (value instanceof Map<?, ?> map) {
            StringBuilder result = new StringBuilder("{");
            boolean first = true;

            for (Map.Entry<?, ?> entry : map.entrySet()) {
                if (!first) result.append(",");
                first = false;

                result.append(stringify(String.valueOf(entry.getKey())));
                result.append(":");
                result.append(stringify(entry.getValue()));
            }

            return result.append("}").toString();
        }
