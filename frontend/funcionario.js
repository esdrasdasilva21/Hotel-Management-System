
'use strict';

// =======================================
// FUNCIONARIO.JS — Área pessoal
// =======================================

// 1. CONFIGURAÇÕES

const API_CONFIG = Object.freeze({
    BASE_URL: 'http://localhost:8080/api',
    PROFILE_ENDPOINT: '/funcionarios/me',
    ATTENDANCE_ENDPOINT: '/presencas/me'
});

const LOGIN_URL = 'index.html';

// 2. REFERÊNCIAS DOM

const DOM = {
    welcomeName: document.getElementById('welcomeName'),

    profileLoading: document.getElementById('profileLoading'),
    profileContent: document.getElementById('profileContent'),

    profileName: document.getElementById('profileName'),
    profileBI: document.getElementById('profileBI'),
    profileCargo: document.getElementById('profileCargo'),
    profileTelefone: document.getElementById('profileTelefone'),
    profileTurno: document.getElementById('profileTurno'),
    profileId: document.getElementById('profileId'),

    attendanceLoading: document.getElementById('attendanceLoading'),
    attendanceError: document.getElementById('attendanceError'),
    attendanceEmpty: document.getElementById('attendanceEmpty'),
    attendanceContent: document.getElementById('attendanceContent'),
    attendanceTableBody: document.getElementById('attendanceTableBody'),

    globalMessage: document.getElementById('globalMessage'),
    btnLogout: document.getElementById('btnLogout')
};

// 3. GESTÃO DA SESSÃO

const AuthSession = {
    getToken() {
        return sessionStorage.getItem('token');
    },

    getProfile() {
        return sessionStorage.getItem('perfil');
    },

    clear() {
        sessionStorage.removeItem('token');
        sessionStorage.removeItem('usuario');
        sessionStorage.removeItem('perfil');
    },

    redirectToLogin() {
        this.clear();
        window.location.replace(LOGIN_URL);
    }
};

// 4. VALIDAÇÃO INICIAL

function validarSessao() {
    const token = AuthSession.getToken();
    const perfil = AuthSession.getProfile();

    if (!token || perfil !== 'FUNCIONARIO') {
        AuthSession.redirectToLogin();
        return false;
    }

    return true;
}

// 5. MENSAGENS

function mostrarMensagemGlobal(mensagem, tipo = 'error') {
    DOM.globalMessage.textContent = mensagem;
    DOM.globalMessage.className = `message ${tipo}`;
    DOM.globalMessage.hidden = false;
}

function ocultarMensagemGlobal() {
    DOM.globalMessage.hidden = true;
    DOM.globalMessage.textContent = '';
}

function mostrarErroHistorico(mensagem) {
    DOM.attendanceError.textContent = mensagem;
    DOM.attendanceError.hidden = false;
}

// 6. COMUNICAÇÃO COM A API

async function apiFetch(endpoint) {
    const token = AuthSession.getToken();

    if (!token) {
        AuthSession.redirectToLogin();
        throw new Error('Sessão não encontrada.');
    }

    const response = await fetch(
        `${API_CONFIG.BASE_URL}${endpoint}`,
        {
            method: 'GET',
            headers: {
                'Authorization': `Bearer ${token}`,
                'Accept': 'application/json'
            },
            cache: 'no-store'
        }
    );

    let data;

    try {
        data = await response.json();
    } catch {
        throw new Error('O servidor devolveu uma resposta inválida.');
    }

    if (response.status === 401) {
        AuthSession.redirectToLogin();
        throw new Error('A sessão expirou. Inicie sessão novamente.');
    }

    if (response.status === 403) {
        throw new Error(
            'Não tem autorização para consultar estes dados.'
        );
    }

    if (!response.ok) {
        throw new Error(
            typeof data.message === 'string'
                ? data.message
                : 'Não foi possível concluir o pedido.'
        );
    }

    return data;
}

// 7. FORMATAÇÃO

function textoSeguro(valor) {
    if (
        valor === null ||
        valor === undefined ||
        String(valor).trim() === ''
    ) {
        return '—';
    }

    return String(valor);
}

function formatarDataHora(valor) {
    if (!valor) return '—';

    const data = new Date(valor);

    if (Number.isNaN(data.getTime())) {
        return String(valor);
    }

    return new Intl.DateTimeFormat('pt-PT', {
        day: '2-digit',
        month: '2-digit',
        year: 'numeric',
        hour: '2-digit',
        minute: '2-digit'
    }).format(data);
}

// 8. CARREGAR PERFIL

async function carregarPerfil() {
    DOM.profileLoading.hidden = false;
    DOM.profileContent.hidden = true;

    try {
        const funcionario = await apiFetch(
            API_CONFIG.PROFILE_ENDPOINT
        );

      if (
    !funcionario ||
    typeof funcionario !== 'object' ||
    Array.isArray(funcionario) ||
    typeof funcionario.nome !== 'string' ||
    !funcionario.nome.trim()
) {
    throw new Error('Os dados do perfil são inválidos.');
}

        DOM.welcomeName.textContent = textoSeguro(funcionario.nome);

        DOM.profileName.textContent = textoSeguro(funcionario.nome);
        DOM.profileBI.textContent = textoSeguro(funcionario.bi);
        DOM.profileCargo.textContent = textoSeguro(funcionario.cargo);
        DOM.profileTelefone.textContent = textoSeguro(funcionario.telefone);
        DOM.profileTurno.textContent = textoSeguro(funcionario.turno);
        DOM.profileId.textContent = textoSeguro(funcionario.id);

        DOM.profileContent.hidden = false;

    } catch (error) {
        console.error('Erro ao carregar perfil:', error);

        mostrarMensagemGlobal(error.message);

    } finally {
        DOM.profileLoading.hidden = true;
    }
}

// 9. CARREGAR HISTÓRICO DE PRESENÇAS

function criarCelula(texto) {
    const td = document.createElement('td');
    td.textContent = texto;
    return td;
}

function criarBadgeEstado(estado) {
    const badge = document.createElement('span');

    badge.classList.add('badge');

    const estadoNormalizado = String(estado || '')
        .trim()
        .toLowerCase();

    if (estadoNormalizado === 'presente') {
        badge.classList.add('badge-present');
        badge.textContent = 'Presente';

    } else if (estadoNormalizado === 'faltou') {
        badge.classList.add('badge-absent');
        badge.textContent = 'Faltou';

    } else {
        badge.textContent = textoSeguro(estado);
    }

    return badge;
}

function renderizarPresencas(presencas) {
    DOM.attendanceTableBody.replaceChildren();

    if (!Array.isArray(presencas)) {
        throw new Error('O histórico recebido tem um formato inválido.');
    }

    if (presencas.length === 0) {
        DOM.attendanceEmpty.hidden = false;
        DOM.attendanceContent.hidden = true;
        return;
    }

    const fragmento = document.createDocumentFragment();

    presencas.forEach(presenca => {
        const tr = document.createElement('tr');

        tr.appendChild(
            criarCelula(formatarDataHora(presenca.dataHora))
        );

        const estadoCell = document.createElement('td');
        estadoCell.appendChild(
            criarBadgeEstado(presenca.estado)
        );

        tr.appendChild(estadoCell);

        fragmento.appendChild(tr);
    });

    DOM.attendanceTableBody.appendChild(fragmento);

    DOM.attendanceEmpty.hidden = true;
    DOM.attendanceContent.hidden = false;
}

async function carregarPresencas() {
    DOM.attendanceLoading.hidden = false;
    DOM.attendanceContent.hidden = true;
    DOM.attendanceEmpty.hidden = true;
    DOM.attendanceError.hidden = true;

    try {
        const presencas = await apiFetch(
            API_CONFIG.ATTENDANCE_ENDPOINT
        );

        renderizarPresencas(presencas);

    } catch (error) {
        console.error('Erro ao carregar histórico:', error);

        mostrarErroHistorico(error.message);

    } finally {
        DOM.attendanceLoading.hidden = true;
    }
}

// 10. TERMINAR SESSÃO

// 10. TERMINAR SESSÃO

async function terminarSessao() {
    const confirmar = window.confirm(
        'Tem a certeza de que pretende terminar a sessão?'
    );

    if (!confirmar) return;

    const token = AuthSession.getToken();

    try {
        if (token) {
            const response = await fetch(
                `${API_CONFIG.BASE_URL}/auth/logout`,
                {
                    method: 'POST',
                    headers: {
                        'Authorization': `Bearer ${token}`,
                        'Accept': 'application/json'
                    },
                    cache: 'no-store'
                }
            );

            if (!response.ok && response.status !== 401) {
                console.error(
                    'Falha ao terminar sessão no servidor. HTTP:',
                    response.status
                );
            }
        }

    } catch (error) {
        console.error(
            'Erro ao terminar sessão no servidor:',
            error
        );

    } finally {
        AuthSession.clear();
        window.location.replace(LOGIN_URL);
    }
}


// 11. INICIALIZAÇÃO

async function inicializarPainel() {
    if (!validarSessao()) return;

    DOM.btnLogout.addEventListener(
        'click',
        terminarSessao
    );

    ocultarMensagemGlobal();

    await Promise.all([
        carregarPerfil(),
        carregarPresencas()
    ]);
}

document.addEventListener(
    'DOMContentLoaded',
    inicializarPainel
);
