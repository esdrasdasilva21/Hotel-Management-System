
// =======================================
// LOGIN.JS — Autenticação via API JWT
// =======================================

// 1. CONFIGURAÇÕES

const API_CONFIG = Object.freeze({
    BASE_URL: 'http://localhost:8080/api',
    LOGIN_ENDPOINT: '/auth/login'
});

const LOGIN_CONFIG = Object.freeze({
    REDIRECT_URL: 'dashboard.html',
    REDIRECT_DELAY: 1200
});

// 2. REFERÊNCIAS DOM

const DOM = {
    loginForm: document.getElementById('loginForm'),
    passwordToggle: document.getElementById('passwordToggle'),

    usuario: document.getElementById('usuario'),
    senha: document.getElementById('senha'),
    btnLogin: document.getElementById('btnLogin'),

    containerUsuario: document.getElementById('containerUsuario'),
    containerSenha: document.getElementById('containerSenha'),

    usuarioError: document.getElementById('uError'),
    senhaError: document.getElementById('sError'),

    successMessage: document.getElementById('successMessage')
};


// 3. VALIDAÇÃO DO DOM

function validateDOM() {
const requiredElements = [
    'loginForm',
    'passwordToggle',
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

// 4. GESTÃO DA SESSÃO JWT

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
};

// 5. GESTÃO DOS ERROS

function clearLoginErrors() {
    DOM.containerUsuario.classList.remove('error');
    DOM.containerSenha.classList.remove('error');

    DOM.usuarioError.classList.remove('show');
    DOM.senhaError.classList.remove('show');

    DOM.usuarioError.textContent = '';
    DOM.senhaError.textContent = '';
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

// 6. ESTADO DO BOTÃO

function setLoginLoading(isLoading) {
    DOM.btnLogin.classList.toggle('loading', isLoading);
    DOM.btnLogin.disabled = isLoading;

    DOM.btnLogin.setAttribute(
        'aria-busy',
        String(isLoading)
    );
}

// 7. VISIBILIDADE DA SENHA

function togglePw(btn) {
    if (!DOM.senha) {
        return;
    }

    const isText = DOM.senha.type === 'text';

    DOM.senha.type = isText ? 'password' : 'text';

    btn.classList.toggle('toggle-active', !isText);
}

// 8. RESPOSTA DA API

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

function getLoginErrorMessage(error) {
    if (error.name === 'ApiResponseError') {
        return error.message;
    }

    if (error instanceof TypeError) {
        return 'Não foi possível conectar ao servidor. Verifica a tua conexão.';
    }

    if (error instanceof SyntaxError) {
        return 'O servidor devolveu uma resposta inválida.';
    }

    return 'Ocorreu um erro inesperado durante a autenticação.';
}

function handleLoginResponse(response, data) {
    if (!response.ok) {
        showLoginError(
            typeof data.message === 'string'
                ? data.message
                : 'Utilizador ou palavra-passe incorrectos.'
        );

        return false;
    }

    if (
        typeof data.token !== 'string' ||
        !data.token ||
        typeof data.usuario !== 'string' ||
        !data.usuario
    ) {
        throw new Error('Resposta de autenticação incompleta.');
    }

    AuthSession.save(data.token, data.usuario);

    DOM.successMessage.classList.add('active');

    return true;
}

// 9. AUTENTICAÇÃO

async function doLogin() {
    if (!validateDOM()) {
        return;
    }

    if (DOM.btnLogin.disabled) {
        return;
    }

    const usuario = DOM.usuario.value.trim();
    const senha = DOM.senha.value;

    clearLoginErrors();

    if (!validateLoginFields(usuario, senha)) {
        return;
    }

    setLoginLoading(true);

    try {
        const response = await fetch(
            `${API_CONFIG.BASE_URL}${API_CONFIG.LOGIN_ENDPOINT}`,
            {
                method: 'POST',

                headers: {
                    'Content-Type': 'application/json'
                },

                body: JSON.stringify({
                    usuario,
                    senha
                })
            }
        );

        const data = await parseApiResponse(response);

        const loginSuccessful = handleLoginResponse(
            response,
            data
        );

        if (loginSuccessful) {
            window.setTimeout(() => {
                window.location.href = LOGIN_CONFIG.REDIRECT_URL;
            }, LOGIN_CONFIG.REDIRECT_DELAY);
        }

    } catch (error) {
        console.error('Erro durante o login:', error);

        DOM.senhaError.textContent =
            getLoginErrorMessage(error);

        DOM.senhaError.classList.add('show');

    } finally {
        setLoginLoading(false);
    }
}
// 10. INICIALIZAÇÃO DOS EVENTOS

function initializeLoginEvents() {

    if (!validateDOM()) {
        return;
    }

    DOM.loginForm.addEventListener('submit', (event) => {
        event.preventDefault();
        doLogin();
    });

    DOM.passwordToggle.addEventListener('click', () => {
        togglePw(DOM.passwordToggle);
    });
}

initializeLoginEvents();