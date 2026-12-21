package backend.src.services;

import java.security.SecureRandom;
import java.util.Base64;
import java.util.Map;
import java.util.concurrent.ConcurrentHashMap;

public class AuthService {

    private static final String USUARIO_CORRETO = "admin";
    private static final String SENHA_CORRETA = "2026";

    private final Map<String, String> sessoes =
        new ConcurrentHashMap<>();

    private final SecureRandom random = new SecureRandom();

    public String autenticar(String usuario, String senha) {

        if (usuario == null || senha == null) {
            return null;
        }

        if (!USUARIO_CORRETO.equals(usuario)
                || !SENHA_CORRETA.equals(senha)) {
            return null;
        }

        byte[] bytes = new byte[32];
        random.nextBytes(bytes);

        String token = Base64.getUrlEncoder()
            .withoutPadding()
            .encodeToString(bytes);

        sessoes.put(token, usuario);

        return token;
    }

    public boolean validarToken(String token) {
        return token != null && sessoes.containsKey(token);
    }

    public String obterUsuario(String token) {
        return sessoes.get(token);
    }

    public void terminarSessao(String token) {
        if (token != null) {
            sessoes.remove(token);
        }
    }
}
