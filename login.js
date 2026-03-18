// ═══════════════════════════════════════
//  LOGIN.JS — Autenticação via API JWT
// ═══════════════════════════════════════

const API_CONFIG = Object.freeze({
    BASE_URL: 'http://localhost:8080/api',
    LOGIN_ENDPOINT: '/auth/login'
});

const LOGIN_CONFIG = Object.freeze({
    REDIRECT_URL: 'dashboard.html',
    REDIRECT_DELAY: 1200
});

function togglePw(btn) {
  const inp    = document.getElementById('senha');
  const isText = inp.type === 'text';
  inp.type = isText ? 'password' : 'text';

  if (isText) {
    btn.classList.remove('toggle-active');
  } else {
    btn.classList.add('toggle-active');
  }
}
function validateLoginFields(usuario, senha) {
    let isValid = true;

    if (typeof usuario !== 'string' || !usuario.trim()) {
        DOM.containerUsuario.classList.add('error');

        DOM.usuarioError.textContent =
            'Por favor, insira um utilizador válido.';

        DOM.usuarioError.classList.add('show');

        isValid = false;
    }

    if (typeof senha !== 'string' || !senha) {
        DOM.containerSenha.classList.add('error');

        DOM.senhaError.textContent =
            'Por favor, insira a senha.';

        DOM.senhaError.classList.add('show');

        isValid = false;
    }

    return isValid;
}

function setLoginLoading(isLoading) {
    DOM.btnLogin.classList.toggle('loading', isLoading);

    DOM.btnLogin.disabled = isLoading;

    DOM.btnLogin.setAttribute(
        'aria-busy',
        String(isLoading)
    );
}
async function doLogin() {
    if (!validateDOM())
        return;

    const u = DOM.usuario.value.trim();
    const s = DOM.senha.value;
    const btn = DOM.btnLogin;

    const contUsuario = DOM.containerUsuario;
    const contSenha = DOM.containerSenha;

    const errU = DOM.usuarioError;
    const errS = DOM.senhaError;

  // Limpar erros
    contUsuario.classList.remove('error');
    contSenha.classList.remove('error');

    errU.classList.remove('show');
    errS.classList.remove('show');

    errU.textContent = '';
    errS.textContent = '';

  // Validar campos vazios
  if (!u || !s) {
    if (!u) { contUsuario.classList.add('error'); errU.innerText = 'Por favor, insira o utilizador.'; errU.classList.add('show'); }
    if (!s) { contSenha.classList.add('error');   errS.innerText = 'Por favor, insira a senha.';     errS.classList.add('show'); }
    return;
  }

  // Loading
setLoginLoading(false);
 clearLoginErrors();




try {
    const response = await fetch(
        `${API_CONFIG.BASE_URL}${API_CONFIG.LOGIN_ENDPOINT}`,
        {
            method: 'POST',
            headers: {
                'Content-Type': 'application/json'
            },
            body: JSON.stringify({
                usuario: u,
                senha: s
            })
        }
    );

    const data = await parseApiResponse(response);

   AuthSession.save(data.token, data.usuario);

    if (!response.ok) {
        setLoginLoading(false);
    }

} catch (error) {
    console.error('Erro durante o login:', error);

    setLoginLoading(false);

    DOM.senhaError.textContent =
        getLoginErrorMessage(error);

    DOM.senhaError.classList.add('show');
}



    const data = await response.json();

    if (response.ok) {
      // Guardar token no sessionStorage
      sessionStorage.setItem('token', data.token);
      sessionStorage.setItem('usuario', data.usuario);

      // Mostrar ecrã de sucesso
      document.getElementById('successMessage').classList.add('active');
        setTimeout(() => {
      window.location.href = LOGIN_CONFIG.REDIRECT_URL;
  }, LOGIN_CONFIG.REDIRECT_DELAY);

    } else {
      btn.classList.remove('loading');
      contSenha.classList.add('error');
      contUsuario.classList.add('error');
      errS.innerText = data.mensagem || 'Utilizador ou senha incorrectos.';
      errS.classList.add('show');
      contSenha.classList.add('shake');
      contSenha.addEventListener('animationend', () => contSenha.classList.remove('shake'), { once: true });
      document.getElementById('senha').value = '';
      document.getElementById('senha').focus();
    }

  } catch (e) {
    btn.classList.remove('loading');
    errS.innerText = 'Erro ao conectar ao servidor.';
    errS.classList.add('show');
  }

  const DOM = {
    usuario: document.getElementById('usuario'),
    senha: document.getElementById('senha'),
    btnLogin: document.getElementById('btnLogin'),

    containerUsuario: document.getElementById('containerUsuario'),
    containerSenha: document.getElementById('containerSenha'),

    usuarioError: document.getElementById('uError'),
    senhaError: document.getElementById('sError'),

    successMessage: document.getElementById('successMessage')
};

function validateDOM() {
    const requiredElements = [
        'usuario',
        'senha',
        'btnLogin',
        'containerUsuario',
        'containerSenha',
        'usuarioError',
        'senhaError',
        'successMessage'
    ];

    const missingElements = requiredElements.filter(
        element => DOM[element] === null
    );

    if (missingElements.length > 0) {
        console.error(
            'Elementos HTML não encontrados:',
            missingElements
        );

        return false;
    }

    return true;
}
function showLoginError(message) {
    DOM.containerUsuario.classList.add('error');
    DOM.containerSenha.classList.add('error');

    DOM.senhaError.textContent = message;
    DOM.senhaError.classList.add('show');

    DOM.containerSenha.classList.add('shake');

    DOM.containerSenha.addEventListener(
        'animationend',
        () => {
            DOM.containerSenha.classList.remove('shake');
        },
        { once: true }
    );

    DOM.senha.value = '';
    DOM.senha.focus();
}
async function parseApiResponse(response) {
    const contentType = response.headers.get('content-type');

    if (!contentType || !contentType.includes('application/json')) {
        const error = new Error(
            'O servidor devolveu uma resposta num formato inesperado.'
        );

        error.name = 'ApiResponseError';

        throw error;
    }

    return await response.json();
}

function handleLoginResponse(response, data) {
    if (response.ok) {
        if (!data.token || !data.usuario) {
            throw new Error('Resposta de autenticação incompleta.');
        }

        AuthSession.save(data.token, data.usuario);

        DOM.successMessage.classList.add('active');

        setTimeout(() => {
            window.location.href = LOGIN_CONFIG.REDIRECT_URL;
        }, LOGIN_CONFIG.REDIRECT_DELAY);

        return;
    }

    showLoginError(
        data.mensagem || 'Utilizador ou senha incorrectos.'
    );

}
function getLoginErrorMessage(error) {
    if (error instanceof TypeError) {
        return 'Não foi possível conectar ao servidor. Verifica a tua conexão.';
    }

    if (error instanceof SyntaxError) {
        return 'O servidor devolveu uma resposta inválida.';
    }

    if (error.name === 'ApiResponseError') {
        return error.message;
    }

    return 'Ocorreu um erro inesperado durante a autenticação.';
}
const AuthSession = {
    save(token, usuario) {
        if (!token || !usuario) {
            throw new Error('Dados de autenticação inválidos.');
        }

        sessionStorage.setItem('token', token);
        sessionStorage.setItem('usuario', usuario);
    },

    getToken() {
        return sessionStorage.getItem('token');
    },

    getUser() {
        return sessionStorage.getItem('usuario');
    },

    isAuthenticated() {
        return Boolean(this.getToken());
    },

    clear() {
        sessionStorage.removeItem('token');
        sessionStorage.removeItem('usuario');
    }
    AuthSession.clear();
window.location.href = 'login.html';

<span id="uError" aria-live="polite"></span>

<span id="sError" aria-live="polite"></span>
};