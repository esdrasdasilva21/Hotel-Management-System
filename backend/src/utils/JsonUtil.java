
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

        if (value instanceof Iterable<?> items) {
            StringBuilder result = new StringBuilder("[");
            boolean first = true;

            for (Object item : items) {
                if (!first) result.append(",");
                first = false;
                result.append(stringify(item));
            }

            return result.append("]").toString();
        }

        throw new IllegalArgumentException("Tipo JSON não suportado.");
    }

    public static String escape(String value) {
        return value
            .replace("\\", "\\\\")
            .replace("\"", "\\\"")
            .replace("\b", "\\b")
            .replace("\f", "\\f")
            .replace("\n", "\\n")
            .replace("\r", "\\r")
            .replace("\t", "\\t");
    }

    private static final class Parser {

        private final String input;
        private int position;

        Parser(String input) {
            this.input = input;
        }

        boolean isFinished() {
            return position == input.length();
        }

        void skipWhitespace() {
            while (position < input.length()
                    && Character.isWhitespace(input.charAt(position))) {
                position++;
            }
        }

        Object parseValue() {
            skipWhitespace();

            if (position >= input.length()) {
                throw new IllegalArgumentException("JSON incompleto.");
            }

            char current = input.charAt(position);

            if (current == '"') return parseString();
            if (current == '{') return parseObject();
            if (current == '[') return parseArray();

            if (input.startsWith("true", position)) {
                position += 4;
                return true;
            }

            if (input.startsWith("false", position)) {
                position += 5;
                return false;
            }

            if (input.startsWith("null", position)) {
                position += 4;
                return null;
            }

            return parseNumber();
        }

        private Map<String, Object> parseObject() {
            Map<String, Object> result = new LinkedHashMap<>();
            position++;
            skipWhitespace();

            if (consume('}')) return result;

            while (true) {
                skipWhitespace();

                if (position >= input.length()
                        || input.charAt(position) != '"') {
                    throw new IllegalArgumentException("Chave inválida.");
                }

                String key = parseString();
                skipWhitespace();
                require(':');

                Object value = parseValue();
                result.put(key, value);

                skipWhitespace();

                if (consume('}')) return result;

                require(',');
            }
        }

        private java.util.List<Object> parseArray() {
            java.util.List<Object> result = new java.util.ArrayList<>();
            position++;
            skipWhitespace();

            if (consume(']')) return result;

            while (true) {
                result.add(parseValue());
                skipWhitespace();

                if (consume(']')) return result;

                require(',');
            }
        }

        private String parseString() {
            require('"');
            StringBuilder result = new StringBuilder();

            while (position < input.length()) {
                char c = input.charAt(position++);

                if (c == '"') return result.toString();

                if (c == '\\') {
                    if (position >= input.length()) break;

                    char escaped = input.charAt(position++);

                    switch (escaped) {
                        case '"', '\\', '/' -> result.append(escaped);
                        case 'b' -> result.append('\b');
                        case 'f' -> result.append('\f');
                        case 'n' -> result.append('\n');
                        case 'r' -> result.append('\r');
                        case 't' -> result.append('\t');
                        case 'u' -> {
                            if (position + 4 > input.length()) {
                                throw new IllegalArgumentException(
                                    "Escape Unicode inválido."
                                );
                            }

                            String hex = input.substring(
                                position, position + 4
                            );

                            result.append((char) Integer.parseInt(hex, 16));
                            position += 4;
                        }
                        default -> throw new IllegalArgumentException(
                            "Escape inválido."
                        );
                    }
                } else {
                    if (c < 0x20) {
                        throw new IllegalArgumentException(
                            "Carácter inválido na string."
                        );
                    }

                    result.append(c);
                }
            }

            throw new IllegalArgumentException("String não terminada.");
        }

        private Number parseNumber() {
            int start = position;

            if (consume('-')) {}

            while (position < input.length()
                    && Character.isDigit(input.charAt(position))) {
                position++;
            }

            boolean decimal = false;

            if (consume('.')) {
                decimal = true;

                while (position < input.length()
                        && Character.isDigit(input.charAt(position))) {
                    position++;
                }
            }

            if (position < input.length()
                    && (input.charAt(position) == 'e'
                    || input.charAt(position) == 'E')) {
                decimal = true;
                position++;

                if (position < input.length()
                        && (input.charAt(position) == '+'
                        || input.charAt(position) == '-')) {
                    position++;
                }

                while (position < input.length()
                        && Character.isDigit(input.charAt(position))) {
                    position++;
                }
            }

            if (start == position) {
                throw new IllegalArgumentException("Valor JSON inválido.");
            }

            String number = input.substring(start, position);

            try {
                return decimal
                    ? Double.parseDouble(number)
                    : Long.parseLong(number);
            } catch (NumberFormatException e) {
                throw new IllegalArgumentException("Número inválido.");
            }
        }

        private boolean consume(char expected) {
            if (position < input.length()
                    && input.charAt(position) == expected) {
                position++;
                return true;
            }

            return false;
        }

        private void require(char expected) {
            if (!consume(expected)) {
                throw new IllegalArgumentException(
                    "Esperado o carácter: " + expected
                );
            }
        }
    }
}
