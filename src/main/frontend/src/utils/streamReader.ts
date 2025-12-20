// src/utils/streamReader.ts

/**
 * Lit un flux (stream) depuis une réponse fetch et appelle le callback
 * à chaque nouveau morceau (chunk) de texte reçu.
 */
export async function readStream(
    response: Response,
    onChunk: (text: string) => void
) {
    const reader = response.body?.getReader();
    const decoder = new TextDecoder("utf-8");

    if (!reader) return;

    while (true) {
        const { done, value } = await reader.read();
        if (done) break;

        // { stream: true } est important pour garder le contexte des caractères multibytes
        // coupés entre deux paquets.
        const chunk = decoder.decode(value, { stream: true });
        onChunk(chunk);
    }
}