package br.com.mirosmaroliveira.autohome.license;

/**
 * Estados possíveis retornados pela AutoHomeLicenseAPI.
 * O mod só precisa saber se pode ou não operar — detalhes ficam na API.
 */
public enum LicenseStatus {
    /** Licença válida e ativa. */
    ACTIVE,
    /** Licença expirou. */
    EXPIRED,
    /** Licença revogada manualmente. */
    REVOKED,
    /** Licença suspensa temporariamente. */
    SUSPENDED,
    /** Chave não encontrada no servidor. */
    INVALID,
    /** Chave pertence a outra conta Minecraft. */
    ACCOUNT_MISMATCH,
    /** Licença aguardando ativação. */
    PENDING,
    /** Estado desconhecido ou erro de comunicação. */
    UNKNOWN;

    public boolean isOperational() {
        return this == ACTIVE;
    }
}
