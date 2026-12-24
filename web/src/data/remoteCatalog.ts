// 1:1 port of com.example.data.remote.RemoteCatalogManager

export const REMOTE_CATALOG_MANIFEST_URL = 'https://vbagieta.github.io/pokevault-assets/manifest.json';

export interface RemotePartCountsDto {
  sets: number;
  cardsTotal: number;
  cardsMapped: number;
  sealedTotal: number;
  sealedMapped: number;
}

export interface RemoteEraPartDto {
  id: string;
  file: string;
  url: string;
  sizeBytes: number;
  sha256: string;
  counts?: RemotePartCountsDto;
  sets: string[];
}

export interface RemoteEraDto {
  id: string;
  name: string;
  language: string;
  setsCount: number;
  cardsTotal: number;
  cardsMapped: number;
  sealedTotal: number;
  sealedMapped: number;
  totalSizeBytes: number;
  parts: RemoteEraPartDto[];
}

export interface RemoteEraCatalogDto {
  schemaVersion: string;
  generatedAt: string;
  baseUrl: string;
  eras: RemoteEraDto[];
}

export class RemoteCatalogManager {
  async fetchCatalog(manifestUrl = REMOTE_CATALOG_MANIFEST_URL): Promise<RemoteEraCatalogDto> {
    const resp = await fetch(manifestUrl, {
      method: 'GET',
      headers: { Accept: 'application/json' },
      cache: 'no-cache',
    });
    if (!resp.ok) {
      throw new Error(`Nie udało się pobrać katalogu (HTTP ${resp.status}).`);
    }
    const data = (await resp.json()) as RemoteEraCatalogDto;
    if (!data || !Array.isArray(data.eras)) {
      throw new Error('Nieprawidłowy format manifestu katalogu.');
    }
    return data;
  }

  async downloadPartBytes(
    part: RemoteEraPartDto,
    onProgress: (downloadedBytes: number, totalBytes: number) => void,
    signal?: AbortSignal
  ): Promise<Uint8Array> {
    const resp = await fetch(part.url, { method: 'GET', signal });
    if (!resp.ok) {
      throw new Error(`Błąd pobierania ${part.file} (HTTP ${resp.status}).`);
    }
    const contentLen = Number(resp.headers.get('Content-Length') || 0);
    const expectedBytes = part.sizeBytes > 0 ? part.sizeBytes : contentLen;

    if (!resp.body) {
      const buf = new Uint8Array(await resp.arrayBuffer());
      onProgress(buf.byteLength, Math.max(expectedBytes, buf.byteLength));
      await this.verifySha256(buf, part);
      return buf;
    }

    const reader = resp.body.getReader();
    const chunks: Uint8Array[] = [];
    let downloaded = 0;
    let lastReport = 0;

    while (true) {
      const { done, value } = await reader.read();
      if (done) break;
      if (!value) continue;
      chunks.push(value);
      downloaded += value.byteLength;
      if (downloaded - lastReport >= 128 * 1024 || (expectedBytes > 0 && downloaded >= expectedBytes)) {
        lastReport = downloaded;
        onProgress(downloaded, Math.max(expectedBytes, downloaded));
      }
    }
    onProgress(downloaded, Math.max(expectedBytes, downloaded));

    const merged = new Uint8Array(downloaded);
    let offset = 0;
    for (const chunk of chunks) {
      merged.set(chunk, offset);
      offset += chunk.byteLength;
    }
    chunks.length = 0;

    await this.verifySha256(merged, part);
    return merged;
  }

  private async verifySha256(bytes: Uint8Array, part: RemoteEraPartDto): Promise<void> {
    const expectedHash = (part.sha256 ?? '').trim().toLowerCase();
    if (!expectedHash) return;
    if (!globalThis.crypto?.subtle) return; // HTTP non-localhost fallback
    const view = new Uint8Array(bytes.buffer, bytes.byteOffset, bytes.byteLength);
    const digestBuf = await crypto.subtle.digest('SHA-256', view as BufferSource);
    const digestArr = new Uint8Array(digestBuf);
    let actualHash = '';
    for (let i = 0; i < digestArr.length; i++) {
      actualHash += digestArr[i].toString(16).padStart(2, '0');
    }
    if (actualHash !== expectedHash) {
      throw new Error(`Błąd integralności pliku ${part.file} (niezgodna suma SHA-256).`);
    }
  }
}
