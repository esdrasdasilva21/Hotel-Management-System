
package backend.src.utils;

import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.regex.Pattern;

public final class JsonUtil {

    private static final int MAX_PROFUNDIDADE = 128;

    private static final Pattern PADRAO_NUMERO = Pattern.compile(
        "-?(?:0|[1-9][0-9]*)(?:\\.[0-9]+)?(?:[eE][+-]?[0-9]+)?"
    );

    private static final char[] HEX = "0123456789abcdef".toCharArray();

    private JsonUtil() {}

    public static Map<String, Object> parseObject(String json) {
        if (json == null || json.isBlank()) {
            throw new IllegalArgumentException("JSON vazio.");
        }

        Parser parser = new Parser(json);

        Object result = parser.parseValue(0);
        parser.skipWhitespace();

        if (!(result instanceof Map<?, ?>) || !parser.isFinished()) {
            throw new IllegalArgumentException("JSON inválido.");
        }

        @SuppressWarnings("unchecked")
        Map<String, Object> object = (Map<String, Object>) result;

        return object;
    }

    public static String stringify(Object value) {
        if (value == null) {
            return "null";
        }

        if (value instanceof String string) {
            return "\"" + escape(string) + "\"";
        }

        if (value instanceof Number number) {
            String texto = number.toString();

            if (!PADRAO_NUMERO.matcher(texto).matches()) {
                throw new IllegalArgumentException("Número JSON inválido.");
            }

            if ((number instanceof Double || number instanceof Float)
                    && !Double.isFinite(number.doubleValue())) {
                throw new IllegalArgumentException(
                    "Números não finitos não são suportados em JSON."
                );
            }

            return texto;
        }

        if (value instanceof Boolean) {
            return value.toString();
        }

        if (value instanceof Map<?, ?> map) {
            StringBuilder result = new StringBuilder("{");
            boolean first = true;

            for (Map.Entry<?, ?> entry : map.entrySet()) {
                if (!(entry.getKey() instanceof String key)) {
                    throw new IllegalArgumentException(
                        "As chaves dos objectos JSON devem ser strings."
                    );
                }

                if (!first) {
                    result.append(",");
                }

                first = false;

                result.append(stringify(key));
                result.append(":");
                result.append(stringify(entry.getValue()));
            }

            return result.append("}").toString();
        }

        if (value instanceof Iterable<?> items) {
            StringBuilder result = new StringBuilder("[");
            boolean first = true;

            for (Object item : items) {
                if (!first) {
                    result.append(",");
                }

                first = false;
                result.append(stringify(item));
            }

            return result.append("]").toString();
        }

        throw new IllegalArgumentException("Tipo JSON não suportado.");
    }

    public static String escape(String value) {
        if (value == null) {
            throw new IllegalArgumentException("A string não pode ser nula.");
        }

        StringBuilder result = new StringBuilder();

        for (int i = 0; i < value.length(); i++) {
            char c = value.charAt(i);

            switch (c) {
                case '"' -> result.append("\\\"");
                case '\\' -> result.append("\\\\");
                case '\b' -> result.append("\\b");
                case '\f' -> result.append("\\f");
                case '\n' -> result.append("\\n");
                case '\r' -> result.append("\\r");
                case '\t' -> result.append("\\t");

                default -> {
                    if (c < 0x20) {
                        result.append("\\u00");
                        result.append(HEX[(c >> 4) & 0x0F]);
                        result.append(HEX[c & 0x0F]);
                    } else {
                        result.append(c);
                    }
                }
            }
        }

        return result.toString();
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
            while (position < input.length()) {
                char c = input.charAt(position);

                if (c == ' ' || c == '\t' || c == '\n' || c == '\r') {
                    position++;
                } else {
                    break;
                }
            }
        }

        Object parseValue(int depth) {
            skipWhitespace();

            if (depth > MAX_PROFUNDIDADE) {
                throw new IllegalArgumentException(
                    "Profundidade máxima do JSON excedida."
                );
            }

            if (position >= input.length()) {
                throw new IllegalArgumentException("JSON incompleto.");
            }

            char current = input.charAt(position);

            if (current == '"') {
                return parseString();
            }

            if (current == '{') {
                return parseObject(depth + 1);
            }

            if (current == '[') {
                return parseArray(depth + 1);
            }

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

        private Map<String, Object> parseObject(int depth) {
            Map<String, Object> result = new LinkedHashMap<>();

            position++;
            skipWhitespace();

            if (consume('}')) {
                return result;
            }

            while (true) {
                skipWhitespace();

                if (position >= input.length()
                        || input.charAt(position) != '"') {
                    throw new IllegalArgumentException("Chave inválida.");
                }

                String key = parseString();

                if (result.containsKey(key)) {
                    throw new IllegalArgumentException(
                        "Chave JSON duplicada: " + key
                    );
                }

                skipWhitespace();
                require(':');

                Object value = parseValue(depth);
                result.put(key, value);

                skipWhitespace();

                if (consume('}')) {
                    return result;
                }

                require(',');
            }
        }

        private List<Object> parseArray(int depth) {
            List<Object> result = new ArrayList<>();

            position++;
            skipWhitespace();

            if (consume(']')) {
                return result;
            }

            while (true) {
                result.add(parseValue(depth));

                skipWhitespace();

                if (consume(']')) {
                    return result;
                }

                require(',');
            }
        }

        private String parseString() {
            require('"');

            StringBuilder result = new StringBuilder();

            while (position < input.length()) {
                char c = input.charAt(position++);

                if (c == '"') {
                    return result.toString();
                }

                if (c == '\\') {
                    if (position >= input.length()) {
                        throw new IllegalArgumentException(
                            "Escape incompleto."
                        );
                    }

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

                            int code = 0;

                            for (int i = 0; i < 4; i++) {
                                int digit = Character.digit(
                                    input.charAt(position + i), 16
                                );

                                if (digit < 0) {
                                    throw new IllegalArgumentException(
                                        "Escape Unicode inválido."
                                    );
                                }

                                code = (code << 4) | digit;
                            }

                            result.append((char) code);
                            position += 4;
                        }

                        default -> throw new IllegalArgumentException(
                            "Escape inválido."
                        );
                    }
                } else {
                    if (c < 0x20) {
                        throw new IllegalArgumentException(
                            "Carácter de controlo inválido na string."
                        );
                    }

                    result.append(c);
                }
            }

            throw new IllegalArgumentException("String não terminada.");
        }

        private Number parseNumber() {
            int start = position;

            consume('-');

            if (position >= input.length()) {
                throw new IllegalArgumentException("Número inválido.");
            }

            if (consume('0')) {
                if (position < input.length()
                        && isDigit(input.charAt(position))) {
                    throw new IllegalArgumentException(
                        "Zeros iniciais não são permitidos."
                    );
                }
            } else {
                if (!isDigitOneToNine(currentChar())) {
                    throw new IllegalArgumentException("Número inválido.");
                }

                while (position < input.length()
                        && isDigit(input.charAt(position))) {
                    position++;
                }
            }

            boolean decimal = false;

            if (consume('.')) {
                decimal = true;

                if (position >= input.length()
                        || !isDigit(input.charAt(position))) {
                    throw new IllegalArgumentException(
                        "Parte decimal inválida."
                    );
                }

                while (position < input.length()
                        && isDigit(input.charAt(position))) {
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

                if (position >= input.length()
                        || !isDigit(input.charAt(position))) {
                    throw new IllegalArgumentException(
                        "Expoente inválido."
                    );
                }

                while (position < input.length()
                        && isDigit(input.charAt(position))) {
                    position++;
                }
            }

            String number = input.substring(start, position);

            try {
                if (decimal) {
                    double value = Double.parseDouble(number);

                    if (!Double.isFinite(value)) {
                        throw new IllegalArgumentException(
                            "Número fora do intervalo suportado."
                        );
                    }

                    return value;
                }

                return Long.parseLong(number);

            } catch (NumberFormatException e) {
                throw new IllegalArgumentException("Número inválido.");
            }
        }

        private char currentChar() {
            return position < input.length()
                ? input.charAt(position)
                : '\0';
        }

        private boolean isDigit(char c) {
            return c >= '0' && c <= '9';
        }

        private boolean isDigitOneToNine(char c) {
            return c >= '1' && c <= '9';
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
