import { zipSync, unzipSync, strToU8, strFromU8 } from 'fflate';
import { getDb, loadPrefs, savePrefs } from '../db/database';
import type {
  CardCatalogEntity,
  CardCondition,
  CardVariant,
  CollectionItemEntity,
  InstalledModuleMeta,
  ItemPriceSnapshotEntity,
  ItemPriceTrend,
  MarketPriceSource,
  PortfolioSnapshotEntity,
  SealedCollectionItemEntity,
  SealedProductEntity,
  SetEntity,
  VaultPrefs,
} from '../domain/types';
import {
  addDaysToDateKey,
  cardMarketPriceEur,
  cardTcgPriceUsd,
  effectiveCardPricePln,
  effectiveSealedPricePln,
  hasManualOverride,
  isHoloVariant,
  normalizeLangCode,
  resolveCardSource,
  resolveSealedSource,
  sealedMarketPriceEur,
  sealedTcgPriceUsd,
  todayDateKey,
  trendKey,
} from '../domain/models';
import {
  downloadBytesWithProgress,
  fetchCardmarketHistoryIndex,
  fetchCardmarketPrices,
  fetchHistoricalEurPlnRates,
  fetchHistoryDayPrices,
  fetchLiveNbpRate,
  NBP_EUR_URL,
  NBP_USD_URL,
  resolveRateForDate,
  sha256Hex,
} from './remoteClients';
import { invalidateMediaCache } from '../utils/media';
import type { WorkerRequest, WorkerResponse } from '../workers/zipWorker';

let workerSeq = 1;
function unzipModuleInWorker(buffer: ArrayBuffer): Promise<WorkerResponse> {
  return new Promise((resolve, reject) => {
    const worker = new Worker(new URL('../workers/zipWorker.ts', import.meta.url), { type: 'module' });
    const id = workerSeq++;
    worker.onmessage = (e: MessageEvent<WorkerResponse>) => {
      worker.terminate();
      if (e.data.ok) resolve(e.data);
      else reject(new Error(e.data.error || 'Błąd rozpakowywania archiwum ZIP.'));
    };
    worker.onerror = (err) => {
      worker.terminate();
      reject(new Error(err.message || 'Błąd Web Workera ZIP.'));
    };
    const req: WorkerRequest = { id, buffer };
    worker.postMessage(req, [buffer]);
  });
}

function asNum(v: unknown): number | null {
  if (typeof v === 'number' && Number.isFinite(v)) return v;
  if (typeof v === 'string' && v.trim() !== '') {
    const n = Number(v);
    if (Number.isFinite(n)) return n;
  }
  return null;
}

function asStr(v: unknown, fallback = ''): string {
  return typeof v === 'string' ? v.trim() : v == null ? fallback : String(v).trim();
}

function scopedSetId(lang: string, rawSetId: string): string {
  if (!rawSetId) return rawSetId;
  if (rawSetId.includes(':')) return rawSetId;
  return lang === 'en' ? rawSetId : `${lang}:${rawSetId}`;
}

function scopedItemId(lang: string, rawId: string): string {
  if (!rawId) return rawId;
  if (rawId.includes(':')) return rawId;
  return lang === 'en' ? rawId : `${lang}:${rawId}`;
}

export async function importModuleZipBuffer(
  buffer: ArrayBuffer,
  options?: { expectedSha256?: string; fallbackModuleId?: string; eraLabel?: string; onStage?: (msg: string) => void }
): Promise<InstalledModuleMeta> {
  const sha = options?.expectedSha256 || (await sha256Hex(buffer));
  options?.onStage?.('Rozpakowywanie archiwum ZIP…');
  const parsed = await unzipModuleInWorker(buffer);

  const manifest = (parsed.manifest ?? {}) as Record<string, unknown>;
  const moduleId = (asStr(manifest.moduleId) || options?.fallbackModuleId || `MOD_${Date.now()}`).toUpperCase();
  const builtAt = asStr(manifest.builtAt) || new Date().toISOString();
  const schemaVersion = asStr(manifest.schemaVersion) || '1.0.0';
  const rawSets = parsed.sets ?? [];
  const rawCards = parsed.cards ?? [];
  const rawSealed = parsed.sealed ?? [];
  const rawImages = parsed.images ?? [];

  const db = await getDb();

  // Preserve existing prices/manual overrides/preferred sources on module update
  const existingCardsMap = new Map<string, CardCatalogEntity>();
  const existingSealedMap = new Map<string, SealedProductEntity>();
  {
    const tx = db.transaction(['cards', 'sealedProducts'], 'readonly');
    const [allC, allS] = await Promise.all([
      tx.objectStore('cards').getAll(),
      tx.objectStore('sealedProducts').getAll(),
    ]);
    for (const c of allC) existingCardsMap.set(c.cardId, c);
    for (const s of allS) existingSealedMap.set(s.sealedId, s);
  }

  options?.onStage?.(`Zapisywanie ${rawImages.length} grafik…`);
  const imageKeyByRel = new Map<string, string>();
  const IMG_BATCH = 250;
  for (let i = 0; i < rawImages.length; i += IMG_BATCH) {
    const slice = rawImages.slice(i, i + IMG_BATCH);
    const tx = db.transaction('moduleImages', 'readwrite');
    for (const img of slice) {
      const cleanRel = img.path.replace(/\\/g, '/').replace(/^\/+/, '');
      const key = `modimg://${moduleId}/${cleanRel}`;
      imageKeyByRel.set(cleanRel.toLowerCase(), key);
      void tx.store.put(new Blob([img.bytes], { type: img.mime }), key);
    }
    await tx.done;
  }

  const resolveImg = (rel?: string | null): string | null => {
    if (!rel) return null;
    const clean = rel.replace(/\\/g, '/').replace(/^\/+/, '').toLowerCase();
    return imageKeyByRel.get(clean) ?? null;
  };

  // Build sets first (language of set is authoritative!)
  const setByRawId = new Map<string, SetEntity>();
  const setsToPut: SetEntity[] = [];
  const eraCandidates = new Set<string>();
  const now = Date.now();

  for (const s of rawSets) {
    const rawId = asStr(s.id);
    if (!rawId) continue;
    const lang = normalizeLangCode(asStr(s.language, 'en'));
    const fullSetId = scopedSetId(lang, rawId);
    const era = asStr(s.era);
    if (era) eraCandidates.add(era);
    const imgKey = resolveImg(asStr(s.imagePath));
    const entity: SetEntity = {
      setId: fullSetId,
      name: asStr(s.name, rawId),
      logoUrl: imgKey,
      symbolUrl: imgKey,
      officialCount: 0,
      totalCount: 0,
      releaseDate: asStr(s.releaseDate) || null,
      cardsSynced: true,
      updatedAt: now,
      language: lang,
      apiSetId: asStr(s.code) || rawId,
      moduleId,
    };
    setByRawId.set(rawId.toLowerCase(), entity);
    setByRawId.set(fullSetId.toLowerCase(), entity);
    setsToPut.push(entity);
  }

  const cardCountBySet = new Map<string, number>();
  const cardsToPut: CardCatalogEntity[] = [];
  for (const c of rawCards) {
    const rawCardId = asStr(c.id);
    const rawSetId = asStr(c.setId);
    if (!rawCardId || !rawSetId) continue;
    const setEnt = setByRawId.get(rawSetId.toLowerCase());
    // Inherit language STRICTLY from matching set!
    const lang = setEnt ? setEnt.language : normalizeLangCode(asStr(c.language, 'en'));
    const setId = setEnt ? setEnt.setId : scopedSetId(lang, rawSetId);
    const cardId = scopedItemId(lang, rawCardId);
    const printings = Array.isArray(c.printings)
      ? c.printings.map((p) => String(p).toLowerCase())
      : ['normal'];

    const hasNormal = printings.some((p) => p.includes('normal') || p.includes('unlimited') || p.includes('non-holo'));
    const hasHolo = printings.some((p) => (p.includes('holo') && !p.includes('reverse') && !p.includes('non-holo')) || p.includes('foil'));
    const hasReverse = printings.some((p) => p.includes('reverse'));
    const hasFirstEdition = printings.some((p) => p.includes('1st') || p.includes('first'));

    const existing = existingCardsMap.get(cardId);
    const numStr = asStr(c.number);
    const localId = numStr.includes('/') ? numStr.split('/')[0].trim() : numStr || rawCardId;

    const entity: CardCatalogEntity = {
      cardId,
      setId,
      setName: setEnt?.name ?? rawSetId,
      localId,
      setCardCount: 0,
      displayNumber: numStr || '—',
      name: asStr(c.name, rawCardId),
      rarity: asStr(c.rarity, 'Common'),
      category: 'Pokemon',
      imageUrl: resolveImg(asStr(c.imagePath)) ?? existing?.imageUrl ?? null,
      hasNormal: hasNormal || (!hasHolo && !hasReverse && !hasFirstEdition),
      hasHolo,
      hasReverse,
      hasFirstEdition,
      trendEur: existing?.trendEur ?? null,
      trendHoloEur: existing?.trendHoloEur ?? null,
      avg7Eur: existing?.avg7Eur ?? null,
      avgHoloEur: existing?.avgHoloEur ?? null,
      lowEur: existing?.lowEur ?? null,
      lowHoloEur: existing?.lowHoloEur ?? null,
      cardmarketUpdated: existing?.cardmarketUpdated ?? null,
      priceUpdatedAt: existing?.priceUpdatedAt ?? 0,
      manualPricePln: existing?.manualPricePln ?? null,
      language: lang,
      apiCardId: rawCardId,
      cardmarketProductId: asNum(c.cardmarketId) ?? existing?.cardmarketProductId ?? null,
      tcgplayerProductId: asNum(c.tcgplayerId) ?? existing?.tcgplayerProductId ?? null,
      tcgMarketUsd: existing?.tcgMarketUsd ?? null,
      tcgLowUsd: existing?.tcgLowUsd ?? null,
      tcgMarketHoloUsd: existing?.tcgMarketHoloUsd ?? null,
      tcgLowHoloUsd: existing?.tcgLowHoloUsd ?? null,
      preferredPriceSource: existing?.preferredPriceSource ?? null,
    };
    cardsToPut.push(entity);
    cardCountBySet.set(setId, (cardCountBySet.get(setId) ?? 0) + 1);
  }

  for (const s of setsToPut) {
    const cnt = cardCountBySet.get(s.setId) ?? 0;
    s.officialCount = cnt;
    s.totalCount = cnt;
  }
  for (const c of cardsToPut) {
    c.setCardCount = cardCountBySet.get(c.setId) ?? 0;
  }

  const sealedToPut: SealedProductEntity[] = [];
  for (const sp of rawSealed) {
    const rawId = asStr(sp.id);
    const rawSetId = asStr(sp.setId);
    if (!rawId || !rawSetId) continue;
    const setEnt = setByRawId.get(rawSetId.toLowerCase());
    const lang = setEnt ? setEnt.language : 'en';
    const setId = setEnt ? setEnt.setId : scopedSetId(lang, rawSetId);
    const sealedId = scopedItemId(lang, rawId);
    const existing = existingSealedMap.get(sealedId);

    sealedToPut.push({
      sealedId,
      setId,
      setName: setEnt?.name ?? rawSetId,
      setCode: setEnt?.apiSetId ?? rawSetId,
      name: asStr(sp.name, rawId),
      imageUrl: resolveImg(asStr(sp.imagePath)) ?? existing?.imageUrl ?? null,
      trendEur: existing?.trendEur ?? null,
      avg7Eur: existing?.avg7Eur ?? null,
      lowEur: existing?.lowEur ?? null,
      cardmarketUpdated: existing?.cardmarketUpdated ?? null,
      priceUpdatedAt: existing?.priceUpdatedAt ?? 0,
      manualPricePln: existing?.manualPricePln ?? null,
      language: lang,
      cardmarketProductId: asNum(sp.cardmarketId) ?? existing?.cardmarketProductId ?? null,
      tcgplayerProductId: asNum(sp.tcgplayerId) ?? existing?.tcgplayerProductId ?? null,
      tcgMarketUsd: existing?.tcgMarketUsd ?? null,
      tcgLowUsd: existing?.tcgLowUsd ?? null,
      preferredPriceSource: existing?.preferredPriceSource ?? null,
    });
  }

  options?.onStage?.(`Zapisywanie katalogu (${setsToPut.length} setów, ${cardsToPut.length} kart)…`);
  {
    const tx = db.transaction('sets', 'readwrite');
    for (const s of setsToPut) void tx.store.put(s);
    await tx.done;
  }
  const DB_BATCH = 2000;
  for (let i = 0; i < cardsToPut.length; i += DB_BATCH) {
    const tx = db.transaction('cards', 'readwrite');
    for (const c of cardsToPut.slice(i, i + DB_BATCH)) void tx.store.put(c);
    await tx.done;
  }
  for (let i = 0; i < sealedToPut.length; i += DB_BATCH) {
    const tx = db.transaction('sealedProducts', 'readwrite');
    for (const sp of sealedToPut.slice(i, i + DB_BATCH)) void tx.store.put(sp);
    await tx.done;
  }

  const meta: InstalledModuleMeta = {
    moduleId,
    eraLabel: options?.eraLabel || [...eraCandidates][0] || moduleId,
    builtAt,
    schemaVersion,
    setsCount: setsToPut.length,
    cardsCount: cardsToPut.length,
    sealedCount: sealedToPut.length,
    setIds: setsToPut.map((s) => s.setId),
    sha256: sha,
    importedAtMillis: now,
  };

  const prefs = await loadPrefs();
  const nextModules = [...prefs.installedModules.filter((m) => m.moduleId !== moduleId), meta];
  await savePrefs({ ...prefs, installedModules: nextModules });
  invalidateMediaCache();
  return meta;
}

export async function downloadAndInstallRemoteEra(
  parts: Array<{ id: string; file: string; url: string; sizeBytes: number; sha256: string }>,
  eraLabel: string,
  onProgress?: (pct: number, status: string) => void
): Promise<InstalledModuleMeta[]> {
  const installed: InstalledModuleMeta[] = [];
  const totalBytes = parts.reduce((acc, p) => acc + (p.sizeBytes || 0), 0) || 1;
  let completedBytes = 0;

  for (let idx = 0; idx < parts.length; idx++) {
    const part = parts[idx];
    const partLabel = parts.length > 1 ? `${eraLabel} (${idx + 1}/${parts.length})` : eraLabel;
    onProgress?.(Math.round((completedBytes / totalBytes) * 100), `Pobieranie ${partLabel}…`);
    const buf = await downloadBytesWithProgress(part.url, part.sizeBytes, (loaded) => {
      const pct = Math.min(99, Math.round(((completedBytes + loaded) / totalBytes) * 100));
      onProgress?.(pct, `Pobieranie ${partLabel}… ${pct}%`);
    });
    const meta = await importModuleZipBuffer(buf, {
      expectedSha256: part.sha256,
      fallbackModuleId: part.id,
      eraLabel,
      onStage: (msg) => onProgress?.(Math.min(99, Math.round(((completedBytes + part.sizeBytes) / totalBytes) * 100)), `${partLabel}: ${msg}`),
    });
    completedBytes += part.sizeBytes || buf.byteLength;
    installed.push(meta);
  }
  onProgress?.(100, `Zainstalowano ${eraLabel}.`);
  return installed;
}

export async function deleteModule(moduleId: string): Promise<void> {
  const db = await getDb();
  const prefs = await loadPrefs();
  const mod = prefs.installedModules.find((m) => m.moduleId.toUpperCase() === moduleId.toUpperCase());
  const ownedCardIds = new Set((await db.getAll('collectionItems')).map((i) => i.cardId));
  const ownedSealedIds = new Set((await db.getAll('sealedCollectionItems')).map((i) => i.sealedId));
  const setIdSet = new Set(mod?.setIds ?? []);

  // Delete sets belonging to module
  const allSets = await db.getAll('sets');
  for (const s of allSets) {
    if (s.moduleId?.toUpperCase() === moduleId.toUpperCase() || setIdSet.has(s.setId)) {
      setIdSet.add(s.setId);
      await db.delete('sets', s.setId);
    }
  }

  // Delete unowned cards/sealed from those sets
  const allCards = await db.getAll('cards');
  {
    const tx = db.transaction('cards', 'readwrite');
    for (const c of allCards) {
      if (setIdSet.has(c.setId) && !ownedCardIds.has(c.cardId)) {
        await tx.store.delete(c.cardId);
      }
    }
    await tx.done;
  }
  const allSealed = await db.getAll('sealedProducts');
  {
    const tx = db.transaction('sealedProducts', 'readwrite');
    for (const sp of allSealed) {
      if (setIdSet.has(sp.setId) && !ownedSealedIds.has(sp.sealedId)) {
        await tx.store.delete(sp.sealedId);
      }
    }
    await tx.done;
  }

  // Delete module images with prefix
  const prefix = `modimg://${moduleId.toUpperCase()}/`;
  {
    const tx = db.transaction('moduleImages', 'readwrite');
    let cursor = await tx.store.openKeyCursor();
    while (cursor) {
      if (String(cursor.key).toUpperCase().startsWith(prefix)) {
        await cursor.delete();
      }
      cursor = await cursor.continue();
    }
    await tx.done;
  }

  await savePrefs({
    ...prefs,
    installedModules: prefs.installedModules.filter((m) => m.moduleId.toUpperCase() !== moduleId.toUpperCase()),
  });
  invalidateMediaCache();
}

// =========================================================================
// Prices & History Sync (cradmarket-prices + NBP EUR/PLN & USD/PLN)
// =========================================================================

export async function syncCardmarketPrices(
  onStatus?: (msg: string) => void
): Promise<{ updatedCards: number; updatedSealed: number; eurPln: number; usdPln: number }> {
  onStatus?.('Pobieranie cen i kursów z cradmarket-prices…');
  // Fetch prices.json + history/index.json in parallel (prices.json already contains NBP eur_pln & usd_pln!)
  const [snap, histIdx] = await Promise.all([
    fetchCardmarketPrices(),
    fetchCardmarketHistoryIndex(),
  ]);

  const prefs = await loadPrefs();
  // Use EUR/PLN and USD/PLN straight from cradmarket-prices/prices.json; fall back to NBP only if missing
  let eurPln = snap.eurPln ?? prefs.eurPlnRate;
  let usdPln = snap.usdPln ?? prefs.usdPlnRate;
  let eurDate = snap.eurPlnDate ?? prefs.eurPlnRateDate;
  let usdDate = snap.usdPlnDate ?? prefs.usdPlnRateDate;
  if (!snap.eurPln || !snap.usdPln) {
    const [nbpEur, nbpUsd] = await Promise.all([
      !snap.eurPln ? fetchLiveNbpRate(NBP_EUR_URL) : Promise.resolve(null),
      !snap.usdPln ? fetchLiveNbpRate(NBP_USD_URL) : Promise.resolve(null),
    ]);
    if (nbpEur) {
      eurPln = nbpEur.rate;
      eurDate = nbpEur.date;
    }
    if (nbpUsd) {
      usdPln = nbpUsd.rate;
      usdDate = nbpUsd.date;
    }
  }

  const avgIdx = snap.fields.indexOf('avg');
  const lowIdx = snap.fields.indexOf('low');
  const trendIdx = snap.fields.indexOf('trend');
  const avg7Idx = snap.fields.indexOf('avg7');

  // Pull avg-holo from latest history snapshot and reuse it for historical backfill (zero duplicate download!)
  const holoByCmId: Record<string, number> = {};
  const prefetchedDays: Record<string, Awaited<ReturnType<typeof fetchHistoryDayPrices>>> = {};
  if (histIdx && histIdx.dates.length > 0) {
    const latestDate = histIdx.dates[histIdx.dates.length - 1];
    const dayData = await fetchHistoryDayPrices(latestDate);
    if (dayData) {
      prefetchedDays[latestDate] = dayData;
      const hIdx = dayData.fields.indexOf('avg-holo');
      if (hIdx >= 0) {
        for (const [idStr, row] of Object.entries(dayData.prices)) {
          const val = row?.[hIdx];
          if (typeof val === 'number' && val > 0) holoByCmId[idStr] = val;
        }
      }
    }
  }

  const db = await getDb();
  const now = Date.now();
  const [allCards, allSealed] = await Promise.all([db.getAll('cards'), db.getAll('sealedProducts')]);
  let updatedCards = 0;
  let updatedSealed = 0;

  const changedCards: CardCatalogEntity[] = [];
  for (const c of allCards) {
    const cmId = c.cardmarketProductId;
    if (!cmId || cmId <= 0) continue;
    const key = String(cmId);
    const row = snap.prices[key];
    const holo = holoByCmId[key] ?? null;
    if (!row && !holo) continue;
    const avg = avgIdx >= 0 ? row?.[avgIdx] ?? null : null;
    const avg7 = avg7Idx >= 0 ? row?.[avg7Idx] ?? null : null;
    const low = lowIdx >= 0 ? row?.[lowIdx] ?? null : null;
    const trend = trendIdx >= 0 ? row?.[trendIdx] ?? null : null;
    changedCards.push({
      ...c,
      avg7Eur: avg && avg > 0 ? avg : avg7 && avg7 > 0 ? avg7 : c.avg7Eur,
      trendEur: trend && trend > 0 ? trend : c.trendEur,
      lowEur: low && low > 0 ? low : c.lowEur,
      avgHoloEur: holo && holo > 0 ? holo : c.avgHoloEur,
      cardmarketUpdated: snap.sourceDate || snap.updatedAt,
      priceUpdatedAt: now,
    });
    updatedCards++;
  }

  const changedSealed: SealedProductEntity[] = [];
  for (const sp of allSealed) {
    const cmId = sp.cardmarketProductId;
    if (!cmId || cmId <= 0) continue;
    const row = snap.prices[String(cmId)];
    if (!row) continue;
    const avg = avgIdx >= 0 ? row?.[avgIdx] ?? null : null;
    const avg7 = avg7Idx >= 0 ? row?.[avg7Idx] ?? null : null;
    const low = lowIdx >= 0 ? row?.[lowIdx] ?? null : null;
    const trend = trendIdx >= 0 ? row?.[trendIdx] ?? null : null;
    changedSealed.push({
      ...sp,
      avg7Eur: avg && avg > 0 ? avg : avg7 && avg7 > 0 ? avg7 : sp.avg7Eur,
      trendEur: trend && trend > 0 ? trend : sp.trendEur,
      lowEur: low && low > 0 ? low : sp.lowEur,
      cardmarketUpdated: snap.sourceDate || snap.updatedAt,
      priceUpdatedAt: now,
    });
    updatedSealed++;
  }

  onStatus?.(`Zapisywanie cen (${updatedCards} kart, ${updatedSealed} produktów)…`);
  for (let i = 0; i < changedCards.length; i += 2000) {
    const tx = db.transaction('cards', 'readwrite');
    for (const c of changedCards.slice(i, i + 2000)) void tx.store.put(c);
    await tx.done;
  }
  for (let i = 0; i < changedSealed.length; i += 2000) {
    const tx = db.transaction('sealedProducts', 'readwrite');
    for (const sp of changedSealed.slice(i, i + 2000)) void tx.store.put(sp);
    await tx.done;
  }

  await savePrefs({
    ...prefs,
    eurPlnRate: eurPln,
    usdPlnRate: usdPln,
    eurPlnRateDate: eurDate,
    usdPlnRateDate: usdDate,
    lastPriceSyncAtMillis: now,
    lastCmPriceTag: snap.sourceDate || snap.updatedAt,
  });

  await recordTodaySnapshot(eurPln, usdPln);
  await syncHistoricalCardmarketPrices(onStatus, histIdx, prefetchedDays);
  return { updatedCards, updatedSealed, eurPln, usdPln };
}

let historySyncPromise: Promise<void> | null = null;

export async function syncHistoricalCardmarketPrices(
  onStatus?: (msg: string) => void,
  prefetchedIndex?: Awaited<ReturnType<typeof fetchCardmarketHistoryIndex>>,
  prefetchedDays?: Record<string, Awaited<ReturnType<typeof fetchHistoryDayPrices>>>
): Promise<void> {
  if (historySyncPromise) return historySyncPromise;
  historySyncPromise = (async () => {
    const db = await getDb();
    const index = prefetchedIndex ?? (await fetchCardmarketHistoryIndex());
    if (!index || index.dates.length === 0) return;

    const [allCards, allSealed] = await Promise.all([db.getAll('cards'), db.getAll('sealedProducts')]);
    const cardsByCm = new Map<string, CardCatalogEntity[]>();
    const sealedByCm = new Map<string, SealedProductEntity[]>();

    for (const c of allCards) {
      if (c.cardmarketProductId && c.cardmarketProductId > 0) {
        const k = String(c.cardmarketProductId);
        const list = cardsByCm.get(k);
        if (list) list.push(c);
        else cardsByCm.set(k, [c]);
      }
    }
    for (const sp of allSealed) {
      if (sp.cardmarketProductId && sp.cardmarketProductId > 0) {
        const k = String(sp.cardmarketProductId);
        const list = sealedByCm.get(k);
        if (list) list.push(sp);
        else sealedByCm.set(k, [sp]);
      }
    }
    if (cardsByCm.size === 0 && sealedByCm.size === 0) return;

    const prefs = await loadPrefs();
    const todayKey = todayDateKey();
    const existingPortfolioDates = new Set(
      (await db.getAllFromIndex('portfolioSnapshots', 'by_source', 'CARDMARKET')).map((s) => s.dateKey)
    );

    const totalMapped = cardsByCm.size + sealedByCm.size;
    const missingDates: string[] = [];
    for (const dateKey of index.dates) {
      const existingCount = await db.countFromIndex('itemPriceSnapshots', 'by_date_source', [dateKey, 'CARDMARKET']);
      const targetMin = Math.max(1, Math.floor(totalMapped * 0.65));
      if (existingCount < targetMin) missingDates.push(dateKey);
    }

    if (missingDates.length > 0) {
      const earliest = addDaysToDateKey(missingDates[0], -7);
      const latest = missingDates[missingDates.length - 1];
      const nbpRates = await fetchHistoricalEurPlnRates(earliest, latest);
      const now = Date.now();

      for (const dateKey of missingDates) {
        onStatus?.(`Synchronizacja historii cen (${dateKey})…`);
        const day = prefetchedDays?.[dateKey] ?? (await fetchHistoryDayPrices(dateKey));
        if (!day) continue;
        const avgIdx = day.fields.indexOf('avg');
        const avg7Idx = day.fields.indexOf('avg7');
        const avg30Idx = day.fields.indexOf('avg30');
        const avgHoloIdx = day.fields.indexOf('avg-holo');
        const dayRate = resolveRateForDate(dateKey, nbpRates, prefs.eurPlnRate);
        const batch: ItemPriceSnapshotEntity[] = [];

        const pickPos = (row: Array<number | null>, idx: number): number | null => {
          if (idx < 0) return null;
          const v = row[idx];
          return typeof v === 'number' && v > 0 ? v : null;
        };

        for (const [cmId, cards] of cardsByCm) {
          const row = day.prices[cmId];
          if (!row) continue;
          const avgEur = pickPos(row, avgIdx) ?? pickPos(row, avg7Idx) ?? pickPos(row, avg30Idx);
          const avgHoloEur = pickPos(row, avgHoloIdx);
          const avgPln = avgEur != null ? avgEur * dayRate : null;
          const avgHoloPln = avgHoloEur != null ? avgHoloEur * dayRate : null;
          const eff = avgPln ?? avgHoloPln;
          if (!eff) continue;
          for (const c of cards) {
            batch.push({
              itemType: 'card',
              itemId: c.cardId,
              dateKey,
              priceSource: 'CARDMARKET',
              pricePln: eff,
              avgPricePln: avgPln,
              avgHoloPricePln: avgHoloPln,
              manualPricePln: c.manualPricePln && c.manualPricePln > 0 ? c.manualPricePln : null,
              eurPlnRate: dayRate,
              recordedAt: now,
            });
          }
        }

        for (const [cmId, sps] of sealedByCm) {
          const row = day.prices[cmId];
          if (!row) continue;
          const avgEur = pickPos(row, avgIdx) ?? pickPos(row, avg7Idx) ?? pickPos(row, avg30Idx);
          if (avgEur == null) continue;
          const avgPln = avgEur * dayRate;
          for (const sp of sps) {
            batch.push({
              itemType: 'sealed',
              itemId: sp.sealedId,
              dateKey,
              priceSource: 'CARDMARKET',
              pricePln: avgPln,
              avgPricePln: avgPln,
              manualPricePln: sp.manualPricePln && sp.manualPricePln > 0 ? sp.manualPricePln : null,
              eurPlnRate: dayRate,
              recordedAt: now,
            });
          }
        }

        // Fire all puts synchronously per transaction batch (20-50x faster than awaiting each put!)
        for (let i = 0; i < batch.length; i += 2000) {
          const tx = db.transaction('itemPriceSnapshots', 'readwrite');
          for (const snap of batch.slice(i, i + 2000)) void tx.store.put(snap);
          await tx.done;
        }
      }
    }

    // Always rebuild missing / backfilled past portfolio days from local item snapshots
    if (missingDates.length > 0 || index.dates.some((d) => d < todayKey && !existingPortfolioDates.has(d))) {
      await refreshBackfilledPortfolioSnapshots(todayKey, prefs.eurPlnRate, prefs.usdPlnRate);
    }
  })().finally(() => {
    historySyncPromise = null;
  });
  return historySyncPromise;
}

export async function refreshBackfilledPortfolioSnapshots(
  todayKey = todayDateKey(),
  eurFallback = 4.3,
  usdFallback = 4.1
): Promise<void> {
  const db = await getDb();
  const [colItems, sealedColItems, allCards, allSealed, existingPortfolio] = await Promise.all([
    db.getAll('collectionItems'),
    db.getAll('sealedCollectionItems'),
    db.getAll('cards'),
    db.getAll('sealedProducts'),
    db.getAllFromIndex('portfolioSnapshots', 'by_source', 'CARDMARKET'),
  ]);
  if (colItems.length === 0 && sealedColItems.length === 0) return;

  const cardById = new Map(allCards.map((c) => [c.cardId, c]));
  const sealedById = new Map(allSealed.map((s) => [s.sealedId, s]));
  const existingByDate = new Map(existingPortfolio.map((s) => [s.dateKey, s]));

  // Collect candidate past dates: existing backfilled rows + any past date present in itemPriceSnapshots
  const candidateDates = new Set<string>();
  for (const s of existingPortfolio) {
    if (s.dateKey < todayKey) {
      const recDate = new Date(s.recordedAt).toISOString().slice(0, 10);
      if (recDate > s.dateKey) candidateDates.add(s.dateKey);
    }
  }
  const ownedCardIds = [...new Set(colItems.map((i) => i.cardId))];
  const ownedSealedIds = [...new Set(sealedColItems.map((i) => i.sealedId))];
  for (const cid of ownedCardIds) {
    const snaps = await db.getAllFromIndex('itemPriceSnapshots', 'by_item', ['card', cid]);
    for (const s of snaps) {
      if (s.priceSource === 'CARDMARKET' && s.dateKey < todayKey && !existingByDate.has(s.dateKey)) {
        candidateDates.add(s.dateKey);
      }
    }
  }
  for (const sid of ownedSealedIds) {
    const snaps = await db.getAllFromIndex('itemPriceSnapshots', 'by_item', ['sealed', sid]);
    for (const s of snaps) {
      if (s.priceSource === 'CARDMARKET' && s.dateKey < todayKey && !existingByDate.has(s.dateKey)) {
        candidateDates.add(s.dateKey);
      }
    }
  }
  if (candidateDates.size === 0) return;

  const totalCostPln =
    colItems.reduce((a, i) => a + i.purchasePricePln * Math.max(1, i.quantity), 0) +
    sealedColItems.reduce((a, i) => a + i.purchasePricePln * Math.max(1, i.quantity), 0);
  const totalCount =
    colItems.reduce((a, i) => a + Math.max(1, i.quantity), 0) +
    sealedColItems.reduce((a, i) => a + Math.max(1, i.quantity), 0);
  const now = Date.now();

  for (const dateKey of [...candidateDates].sort()) {
    let dayTotalPln = 0;
    let dayRate = existingByDate.get(dateKey)?.eurPlnRate ?? 0;

    for (const item of colItems) {
      const card = cardById.get(item.cardId);
      if (!card) continue;
      const qty = Math.max(1, item.quantity);
      const snap = await db.get('itemPriceSnapshots', ['card', card.cardId, dateKey, 'CARDMARKET']);
      if (snap && snap.eurPlnRate > 2.5 && snap.eurPlnRate < 8 && dayRate <= 0) {
        dayRate = snap.eurPlnRate;
      }
      const effRate = dayRate > 2.5 && dayRate < 8 ? dayRate : eurFallback;
      const manualPln = !card.preferredPriceSource && hasManualOverride(card) ? card.manualPricePln! : null;
      const useHolo = isHoloVariant(item.variant) && (card.avgHoloEur ?? 0) > 0;
      const snapPln = useHolo
        ? snap?.avgHoloPricePln ?? snap?.avgPricePln ?? null
        : snap?.avgPricePln ?? snap?.avgHoloPricePln ?? null;
      const unitPln =
        manualPln ??
        (snapPln && snapPln > 0 ? snapPln : null) ??
        effectiveCardPricePln(card, item.variant, effRate, 'AVG', usdFallback, 'CARDMARKET') ??
        0;
      dayTotalPln += unitPln * qty;
    }

    for (const item of sealedColItems) {
      const sp = sealedById.get(item.sealedId);
      if (!sp) continue;
      const qty = Math.max(1, item.quantity);
      const snap = await db.get('itemPriceSnapshots', ['sealed', sp.sealedId, dateKey, 'CARDMARKET']);
      if (snap && snap.eurPlnRate > 2.5 && snap.eurPlnRate < 8 && dayRate <= 0) {
        dayRate = snap.eurPlnRate;
      }
      const effRate = dayRate > 2.5 && dayRate < 8 ? dayRate : eurFallback;
      const manualPln = !sp.preferredPriceSource && hasManualOverride(sp) ? sp.manualPricePln! : null;
      const snapPln = snap?.avgPricePln && snap.avgPricePln > 0 ? snap.avgPricePln : null;
      const unitPln =
        manualPln ??
        snapPln ??
        effectiveSealedPricePln(sp, effRate, 'AVG', usdFallback, 'CARDMARKET') ??
        0;
      dayTotalPln += unitPln * qty;
    }

    const effRate = dayRate > 2.5 && dayRate < 8 ? dayRate : eurFallback;
    if (dayTotalPln > 0) {
      await db.put('portfolioSnapshots', {
        dateKey,
        priceSource: 'CARDMARKET',
        totalValuePln: dayTotalPln,
        totalValueEur: dayTotalPln / effRate,
        totalCostPln,
        eurPlnRate: effRate,
        totalCardsCount: totalCount,
        recordedAt: now,
      });
    }
  }
}

export async function recordTodaySnapshot(overrideEurRate?: number, overrideUsdRate?: number): Promise<void> {
  const db = await getDb();
  const prefs = await loadPrefs();
  const eurRate = overrideEurRate ?? prefs.eurPlnRate;
  const usdRate = overrideUsdRate ?? prefs.usdPlnRate;
  const source = prefs.priceSourceMode;
  const todayKey = todayDateKey();
  const now = Date.now();

  const [colItems, sealedColItems, allCards, allSealed] = await Promise.all([
    db.getAll('collectionItems'),
    db.getAll('sealedCollectionItems'),
    db.getAll('cards'),
    db.getAll('sealedProducts'),
  ]);
  const cardById = new Map(allCards.map((c) => [c.cardId, c]));
  const sealedById = new Map(allSealed.map((s) => [s.sealedId, s]));

  let totalValuePln = 0;
  let totalCostPln = 0;
  let totalCount = 0;

  const itemSnaps: ItemPriceSnapshotEntity[] = [];

  for (const item of colItems) {
    const card = cardById.get(item.cardId);
    if (!card) continue;
    const qty = Math.max(1, item.quantity);
    const unit = effectiveCardPricePln(card, item.variant, eurRate, prefs.priceMetricMode, usdRate, source) ?? 0;
    totalValuePln += unit * qty;
    totalCostPln += item.purchasePricePln * qty;
    totalCount += qty;
  }

  for (const item of sealedColItems) {
    const sp = sealedById.get(item.sealedId);
    if (!sp) continue;
    const qty = Math.max(1, item.quantity);
    const unit = effectiveSealedPricePln(sp, eurRate, prefs.priceMetricMode, usdRate, source) ?? 0;
    totalValuePln += unit * qty;
    totalCostPln += item.purchasePricePln * qty;
    totalCount += qty;
  }

  // Write per-item today snapshots for owned items
  for (const cid of new Set(colItems.map((i) => i.cardId))) {
    const card = cardById.get(cid);
    if (!card) continue;
    const effSource = resolveCardSource(card, source);
    const avg = effSource === 'TCGPLAYER'
      ? (cardTcgPriceUsd(card, 'NORMAL', 'AVG') ?? 0) * usdRate || null
      : (cardMarketPriceEur(card, 'NORMAL', 'AVG') ?? 0) * eurRate || null;
    const low = effSource === 'TCGPLAYER'
      ? (cardTcgPriceUsd(card, 'NORMAL', 'LOW') ?? 0) * usdRate || null
      : (cardMarketPriceEur(card, 'NORMAL', 'LOW') ?? 0) * eurRate || null;
    const avgHolo = effSource === 'TCGPLAYER'
      ? (card.tcgMarketHoloUsd ?? 0) * usdRate || null
      : (card.avgHoloEur ?? 0) * eurRate || null;
    const manual = hasManualOverride(card) ? card.manualPricePln! : null;
    const eff = manual ?? avg ?? avgHolo ?? low;
    if (eff && eff > 0) {
      itemSnaps.push({
        itemType: 'card',
        itemId: cid,
        dateKey: todayKey,
        priceSource: effSource,
        pricePln: eff,
        avgPricePln: avg,
        lowPricePln: low,
        avgHoloPricePln: avgHolo,
        manualPricePln: manual,
        eurPlnRate: eurRate,
        recordedAt: now,
      });
    }
  }

  for (const sid of new Set(sealedColItems.map((i) => i.sealedId))) {
    const sp = sealedById.get(sid);
    if (!sp) continue;
    const effSource = resolveSealedSource(sp, source);
    const avg = effSource === 'TCGPLAYER'
      ? (sealedTcgPriceUsd(sp, 'AVG') ?? 0) * usdRate || null
      : (sealedMarketPriceEur(sp, 'AVG') ?? 0) * eurRate || null;
    const low = effSource === 'TCGPLAYER'
      ? (sealedTcgPriceUsd(sp, 'LOW') ?? 0) * usdRate || null
      : (sealedMarketPriceEur(sp, 'LOW') ?? 0) * eurRate || null;
    const manual = hasManualOverride(sp) ? sp.manualPricePln! : null;
    const eff = manual ?? avg ?? low;
    if (eff && eff > 0) {
      itemSnaps.push({
        itemType: 'sealed',
        itemId: sid,
        dateKey: todayKey,
        priceSource: effSource,
        pricePln: eff,
        avgPricePln: avg,
        lowPricePln: low,
        manualPricePln: manual,
        eurPlnRate: eurRate,
        recordedAt: now,
      });
    }
  }

  if (itemSnaps.length > 0) {
    const tx = db.transaction('itemPriceSnapshots', 'readwrite');
    for (const s of itemSnaps) await tx.store.put(s);
    await tx.done;
  }

  await db.put('portfolioSnapshots', {
    dateKey: todayKey,
    priceSource: source,
    totalValuePln,
    totalValueEur: eurRate > 0 ? totalValuePln / eurRate : 0,
    totalCostPln,
    eurPlnRate: eurRate,
    totalCardsCount: totalCount,
    recordedAt: now,
  });

  if (colItems.length > 0 || sealedColItems.length > 0) {
    await refreshBackfilledPortfolioSnapshots(todayKey, eurRate, usdRate);
  }
}

export async function computeItemTrends(
  prefs: VaultPrefs,
  cards: CardCatalogEntity[],
  sealedProducts: SealedProductEntity[]
): Promise<Map<string, ItemPriceTrend>> {
  const out = new Map<string, ItemPriceTrend>();
  const db = await getDb();
  const rangeDays =
    prefs.cardTrendRange === 'D7' ? 7 : prefs.cardTrendRange === 'D30' ? 30 : prefs.cardTrendRange === 'D90' ? 90 : 3650;
  const cutoff = addDaysToDateKey(todayDateKey(), -rangeDays);

  const allSnaps = await db.getAll('itemPriceSnapshots');
  const grouped = new Map<string, ItemPriceSnapshotEntity[]>();
  for (const s of allSnaps) {
    if (s.dateKey < cutoff) continue;
    const k = `${s.itemType}|${s.itemId}|${s.priceSource}`;
    const arr = grouped.get(k);
    if (arr) arr.push(s);
    else grouped.set(k, [s]);
  }

  const pickVal = (
    snap: ItemPriceSnapshotEntity,
    isManual: boolean,
    isHolo: boolean
  ): number | null => {
    if (isManual) return snap.manualPricePln && snap.manualPricePln > 0 ? snap.manualPricePln : null;
    if (isHolo) {
      return prefs.priceMetricMode === 'LOW'
        ? snap.lowHoloPricePln ?? snap.avgHoloPricePln ?? null
        : snap.avgHoloPricePln ?? snap.lowHoloPricePln ?? null;
    }
    return prefs.priceMetricMode === 'LOW'
      ? snap.lowPricePln ?? snap.avgPricePln ?? null
      : snap.avgPricePln ?? snap.lowPricePln ?? null;
  };

  for (const c of cards) {
    const manual = hasManualOverride(c);
    const src = resolveCardSource(c, prefs.priceSourceMode);
    const series = grouped.get(`card|${c.cardId}|${src}`)?.sort((a, b) => a.dateKey.localeCompare(b.dateKey));
    if (!series || series.length === 0) continue;

    // Normal
    const normalVals = series.map((s) => pickVal(s, manual, false)).filter((v): v is number => v != null && v > 0);
    const curNormal = manual
      ? c.manualPricePln!
      : src === 'TCGPLAYER'
        ? cardTcgPriceUsd(c, 'NORMAL', prefs.priceMetricMode)?.valueOf() != null
          ? cardTcgPriceUsd(c, 'NORMAL', prefs.priceMetricMode)! * prefs.usdPlnRate
          : null
        : cardMarketPriceEur(c, 'NORMAL', prefs.priceMetricMode) != null
          ? cardMarketPriceEur(c, 'NORMAL', prefs.priceMetricMode)! * prefs.eurPlnRate
          : null;
    if (normalVals.length > 0 && curNormal != null && curNormal > 0) {
      const base = normalVals[0];
      const delta = curNormal - base;
      const pct = base > 0.001 ? (delta / base) * 100 : 0;
      if (Math.abs(delta) >= 0.005 && Math.abs(pct) >= 0.05) {
        out.set(trendKey('card', c.cardId, false), { deltaPln: delta, deltaPercent: pct });
      }
    }

    // Holo dedicated
    const holoVals = series.map((s) => pickVal(s, manual, true)).filter((v): v is number => v != null && v > 0);
    const curHolo = !manual && src === 'CARDMARKET' && c.avgHoloEur && c.avgHoloEur > 0
      ? c.avgHoloEur * prefs.eurPlnRate
      : null;
    if (holoVals.length > 0 && curHolo != null && curHolo > 0) {
      const base = holoVals[0];
      const delta = curHolo - base;
      const pct = base > 0.001 ? (delta / base) * 100 : 0;
      if (Math.abs(delta) >= 0.005 && Math.abs(pct) >= 0.05) {
        out.set(trendKey('card', c.cardId, true), { deltaPln: delta, deltaPercent: pct });
      }
    }
  }

  for (const sp of sealedProducts) {
    const manual = hasManualOverride(sp);
    const src = resolveSealedSource(sp, prefs.priceSourceMode);
    const series = grouped.get(`sealed|${sp.sealedId}|${src}`)?.sort((a, b) => a.dateKey.localeCompare(b.dateKey));
    if (!series || series.length === 0) continue;
    const vals = series.map((s) => pickVal(s, manual, false)).filter((v): v is number => v != null && v > 0);
    const cur = manual
      ? sp.manualPricePln!
      : src === 'TCGPLAYER'
        ? sealedTcgPriceUsd(sp, prefs.priceMetricMode) != null
          ? sealedTcgPriceUsd(sp, prefs.priceMetricMode)! * prefs.usdPlnRate
          : null
        : sealedMarketPriceEur(sp, prefs.priceMetricMode) != null
          ? sealedMarketPriceEur(sp, prefs.priceMetricMode)! * prefs.eurPlnRate
          : null;
    if (vals.length > 0 && cur != null && cur > 0) {
      const base = vals[0];
      const delta = cur - base;
      const pct = base > 0.001 ? (delta / base) * 100 : 0;
      if (Math.abs(delta) >= 0.005 && Math.abs(pct) >= 0.05) {
        out.set(trendKey('sealed', sp.sealedId, false), { deltaPln: delta, deltaPercent: pct });
      }
    }
  }

  return out;
}

// =========================================================================
// Collection CRUD
// =========================================================================

export async function addCardToCollection(
  cardId: string,
  variant: CardVariant,
  condition: CardCondition,
  quantity: number,
  purchasePricePln: number
): Promise<void> {
  const db = await getDb();
  await db.add('collectionItems', {
    cardId,
    variant,
    condition,
    quantity: Math.max(1, quantity),
    purchasePricePln: Math.max(0, purchasePricePln),
    addedAt: Date.now(),
  });
  await recordTodaySnapshot();
  void syncHistoricalCardmarketPrices();
}

export async function updateCardEntry(entry: CollectionItemEntity): Promise<void> {
  const db = await getDb();
  await db.put('collectionItems', entry);
  await recordTodaySnapshot();
}

export async function deleteCardEntry(id: number): Promise<void> {
  const db = await getDb();
  await db.delete('collectionItems', id);
  await recordTodaySnapshot();
}

export async function addSealedToCollection(
  sealedId: string,
  condition: CardCondition,
  quantity: number,
  purchasePricePln: number
): Promise<void> {
  const db = await getDb();
  await db.add('sealedCollectionItems', {
    sealedId,
    condition,
    quantity: Math.max(1, quantity),
    purchasePricePln: Math.max(0, purchasePricePln),
    addedAt: Date.now(),
  });
  await recordTodaySnapshot();
  void syncHistoricalCardmarketPrices();
}

export async function updateSealedEntry(entry: SealedCollectionItemEntity): Promise<void> {
  const db = await getDb();
  await db.put('sealedCollectionItems', entry);
  await recordTodaySnapshot();
}

export async function deleteSealedEntry(id: number): Promise<void> {
  const db = await getDb();
  await db.delete('sealedCollectionItems', id);
  await recordTodaySnapshot();
}

export async function setCardManualPrice(cardId: string, manualPricePln: number | null): Promise<void> {
  const db = await getDb();
  const card = await db.get('cards', cardId);
  if (!card) return;
  await db.put('cards', { ...card, manualPricePln: manualPricePln && manualPricePln > 0 ? manualPricePln : null });
  await recordTodaySnapshot();
}

export async function setSealedManualPrice(sealedId: string, manualPricePln: number | null): Promise<void> {
  const db = await getDb();
  const sp = await db.get('sealedProducts', sealedId);
  if (!sp) return;
  await db.put('sealedProducts', { ...sp, manualPricePln: manualPricePln && manualPricePln > 0 ? manualPricePln : null });
  await recordTodaySnapshot();
}

export async function setCardPreferredSource(cardId: string, source: MarketPriceSource): Promise<void> {
  const db = await getDb();
  const card = await db.get('cards', cardId);
  if (!card) return;
  await db.put('cards', { ...card, preferredPriceSource: source });
  await recordTodaySnapshot();
}

export async function setSealedPreferredSource(sealedId: string, source: MarketPriceSource): Promise<void> {
  const db = await getDb();
  const sp = await db.get('sealedProducts', sealedId);
  if (!sp) return;
  await db.put('sealedProducts', { ...sp, preferredPriceSource: source });
  await recordTodaySnapshot();
}

export async function upsertCustomCard(card: CardCatalogEntity, initialEntry?: {
  variant: CardVariant;
  condition: CardCondition;
  quantity: number;
  purchasePricePln: number;
}): Promise<void> {
  const db = await getDb();
  await db.put('cards', card);
  if (initialEntry) {
    await db.add('collectionItems', {
      cardId: card.cardId,
      variant: initialEntry.variant,
      condition: initialEntry.condition,
      quantity: Math.max(1, initialEntry.quantity),
      purchasePricePln: Math.max(0, initialEntry.purchasePricePln),
      addedAt: Date.now(),
    });
  }
  await recordTodaySnapshot();
}

export async function upsertCustomSealed(sealed: SealedProductEntity, initialEntry?: {
  condition: CardCondition;
  quantity: number;
  purchasePricePln: number;
}): Promise<void> {
  const db = await getDb();
  await db.put('sealedProducts', sealed);
  if (initialEntry) {
    await db.add('sealedCollectionItems', {
      sealedId: sealed.sealedId,
      condition: initialEntry.condition,
      quantity: Math.max(1, initialEntry.quantity),
      purchasePricePln: Math.max(0, initialEntry.purchasePricePln),
      addedAt: Date.now(),
    });
  }
  await recordTodaySnapshot();
}

export async function clearCollection(): Promise<void> {
  const db = await getDb();
  await Promise.all([db.clear('collectionItems'), db.clear('sealedCollectionItems'), db.clear('portfolioSnapshots')]);
}

// =========================================================================
// Backup JSON (1:1 compatible with Android schemaVersion 7)
// =========================================================================

export async function exportBackupJson(): Promise<{ json: string; count: number }> {
  const db = await getDb();
  const prefs = await loadPrefs();
  const [colItems, sealedColItems, allCards, allSealed, snapshots] = await Promise.all([
    db.getAll('collectionItems'),
    db.getAll('sealedCollectionItems'),
    db.getAll('cards'),
    db.getAll('sealedProducts'),
    db.getAll('portfolioSnapshots'),
  ]);
  const cardById = new Map(allCards.map((c) => [c.cardId, c]));
  const sealedById = new Map(allSealed.map((s) => [s.sealedId, s]));

  const customSetsMap = new Map<string, { name: string; language: string }>();
  for (const cs of prefs.customSets) {
    if (cs.name.trim() && cs.name.toLowerCase() !== 'custom') {
      customSetsMap.set(cs.name.trim().toLowerCase(), { name: cs.name.trim(), language: cs.language });
    }
  }

  const items = colItems
    .map((entry) => {
      const c = cardById.get(entry.cardId);
      if (!c) return null;
      if (c.cardId.startsWith('custom_') && c.setName && c.setName.toLowerCase() !== 'custom') {
        const key = c.setName.trim().toLowerCase();
        if (!customSetsMap.has(key)) customSetsMap.set(key, { name: c.setName.trim(), language: c.language });
      }
      return {
        cardId: c.cardId,
        setId: c.setId,
        setName: c.setName || 'Custom',
        localId: c.localId,
        setCardCount: c.setCardCount,
        displayNumber: c.displayNumber,
        name: c.name,
        rarity: c.rarity,
        category: c.category,
        imageUrl: null,
        hasNormal: c.hasNormal,
        hasHolo: c.hasHolo,
        hasReverse: c.hasReverse,
        hasFirstEdition: c.hasFirstEdition,
        trendEur: c.trendEur,
        trendHoloEur: c.trendHoloEur,
        avg7Eur: c.avg7Eur,
        avgHoloEur: c.avgHoloEur,
        lowEur: c.lowEur,
        lowHoloEur: c.lowHoloEur,
        manualPricePln: c.manualPricePln,
        language: c.language,
        apiCardId: c.apiCardId,
        cardmarketProductId: c.cardmarketProductId,
        tcgplayerProductId: c.tcgplayerProductId,
        tcgMarketUsd: c.tcgMarketUsd,
        tcgLowUsd: c.tcgLowUsd,
        tcgMarketHoloUsd: c.tcgMarketHoloUsd,
        tcgLowHoloUsd: c.tcgLowHoloUsd,
        preferredPriceSource: c.preferredPriceSource,
        variant: entry.variant,
        condition: entry.condition,
        quantity: entry.quantity,
        purchasePricePln: entry.purchasePricePln,
        addedAt: entry.addedAt,
      };
    })
    .filter(Boolean);

  const sealedItems = sealedColItems
    .map((entry) => {
      const s = sealedById.get(entry.sealedId);
      if (!s) return null;
      return {
        sealedId: s.sealedId,
        setId: s.setId,
        setName: s.setName || 'Custom',
        setCode: s.setCode,
        name: s.name,
        imageUrl: null,
        trendEur: s.trendEur,
        avg7Eur: s.avg7Eur,
        lowEur: s.lowEur,
        manualPricePln: s.manualPricePln,
        language: s.language,
        cardmarketProductId: s.cardmarketProductId,
        tcgplayerProductId: s.tcgplayerProductId,
        tcgMarketUsd: s.tcgMarketUsd,
        tcgLowUsd: s.tcgLowUsd,
        preferredPriceSource: s.preferredPriceSource,
        condition: entry.condition,
        quantity: entry.quantity,
        purchasePricePln: entry.purchasePricePln,
        addedAt: entry.addedAt,
      };
    })
    .filter(Boolean);

  const payload = {
    schemaVersion: 7,
    exportedAt: Date.now(),
    eurPlnRate: prefs.eurPlnRate,
    usdPlnRate: prefs.usdPlnRate,
    items,
    sealedItems,
    customSets: [...customSetsMap.values()],
    snapshots,
  };
  return { json: JSON.stringify(payload, null, 2), count: items.length + sealedItems.length };
}

export async function importBackupJson(rawText: string, replaceExisting: boolean): Promise<number> {
  const payload = JSON.parse(rawText);
  const db = await getDb();
  const prefs = await loadPrefs();

  if (replaceExisting) {
    await Promise.all([db.clear('collectionItems'), db.clear('sealedCollectionItems')]);
  }

  let count = 0;
  const rawItems: Array<Record<string, unknown>> = Array.isArray(payload.items) ? payload.items : [];
  for (const it of rawItems) {
    const cardId = asStr(it.cardId);
    if (!cardId) continue;
    const existing = await db.get('cards', cardId);
    const lang = normalizeLangCode(asStr(it.language, existing?.language ?? 'en'));
    const card: CardCatalogEntity = {
      cardId,
      setId: asStr(it.setId, existing?.setId ?? 'custom'),
      setName: asStr(it.setName, existing?.setName ?? 'Custom'),
      localId: asStr(it.localId, existing?.localId ?? ''),
      setCardCount: asNum(it.setCardCount) ?? existing?.setCardCount ?? 0,
      displayNumber: asStr(it.displayNumber, existing?.displayNumber ?? '—'),
      name: asStr(it.name, existing?.name ?? cardId),
      rarity: asStr(it.rarity, existing?.rarity ?? 'Common'),
      category: asStr(it.category, existing?.category ?? 'Pokemon'),
      imageUrl: existing?.imageUrl ?? null,
      hasNormal: Boolean(it.hasNormal ?? existing?.hasNormal ?? true),
      hasHolo: Boolean(it.hasHolo ?? existing?.hasHolo ?? false),
      hasReverse: Boolean(it.hasReverse ?? existing?.hasReverse ?? false),
      hasFirstEdition: Boolean(it.hasFirstEdition ?? existing?.hasFirstEdition ?? false),
      trendEur: asNum(it.trendEur) ?? existing?.trendEur ?? null,
      trendHoloEur: asNum(it.trendHoloEur) ?? existing?.trendHoloEur ?? null,
      avg7Eur: asNum(it.avg7Eur) ?? existing?.avg7Eur ?? null,
      avgHoloEur: asNum(it.avgHoloEur) ?? existing?.avgHoloEur ?? null,
      lowEur: asNum(it.lowEur) ?? existing?.lowEur ?? null,
      lowHoloEur: asNum(it.lowHoloEur) ?? existing?.lowHoloEur ?? null,
      cardmarketUpdated: existing?.cardmarketUpdated ?? null,
      priceUpdatedAt: existing?.priceUpdatedAt ?? 0,
      manualPricePln: asNum(it.manualPricePln) ?? existing?.manualPricePln ?? null,
      language: lang,
      apiCardId: asStr(it.apiCardId, existing?.apiCardId ?? cardId),
      cardmarketProductId: asNum(it.cardmarketProductId) ?? existing?.cardmarketProductId ?? null,
      tcgplayerProductId: asNum(it.tcgplayerProductId) ?? existing?.tcgplayerProductId ?? null,
      tcgMarketUsd: asNum(it.tcgMarketUsd) ?? existing?.tcgMarketUsd ?? null,
      tcgLowUsd: asNum(it.tcgLowUsd) ?? existing?.tcgLowUsd ?? null,
      tcgMarketHoloUsd: asNum(it.tcgMarketHoloUsd) ?? existing?.tcgMarketHoloUsd ?? null,
      tcgLowHoloUsd: asNum(it.tcgLowHoloUsd) ?? existing?.tcgLowHoloUsd ?? null,
      preferredPriceSource: asStr(it.preferredPriceSource) || existing?.preferredPriceSource || null,
    };
    await db.put('cards', card);
    await db.add('collectionItems', {
      cardId,
      variant: (asStr(it.variant, 'NORMAL') as CardVariant) || 'NORMAL',
      condition: (asStr(it.condition, 'NM') as CardCondition) || 'NM',
      quantity: Math.max(1, asNum(it.quantity) ?? 1),
      purchasePricePln: Math.max(0, asNum(it.purchasePricePln) ?? 0),
      addedAt: asNum(it.addedAt) ?? Date.now(),
    });
    count++;
  }

  const rawSealed: Array<Record<string, unknown>> = Array.isArray(payload.sealedItems) ? payload.sealedItems : [];
  for (const it of rawSealed) {
    const sealedId = asStr(it.sealedId);
    if (!sealedId) continue;
    const existing = await db.get('sealedProducts', sealedId);
    const lang = normalizeLangCode(asStr(it.language, existing?.language ?? 'en'));
    const sp: SealedProductEntity = {
      sealedId,
      setId: asStr(it.setId, existing?.setId ?? 'custom'),
      setName: asStr(it.setName, existing?.setName ?? 'Custom'),
      setCode: asStr(it.setCode, existing?.setCode ?? 'CUSTOM'),
      name: asStr(it.name, existing?.name ?? sealedId),
      imageUrl: existing?.imageUrl ?? null,
      trendEur: asNum(it.trendEur) ?? existing?.trendEur ?? null,
      avg7Eur: asNum(it.avg7Eur) ?? existing?.avg7Eur ?? null,
      lowEur: asNum(it.lowEur) ?? existing?.lowEur ?? null,
      cardmarketUpdated: existing?.cardmarketUpdated ?? null,
      priceUpdatedAt: existing?.priceUpdatedAt ?? 0,
      manualPricePln: asNum(it.manualPricePln) ?? existing?.manualPricePln ?? null,
      language: lang,
      cardmarketProductId: asNum(it.cardmarketProductId) ?? existing?.cardmarketProductId ?? null,
      tcgplayerProductId: asNum(it.tcgplayerProductId) ?? existing?.tcgplayerProductId ?? null,
      tcgMarketUsd: asNum(it.tcgMarketUsd) ?? existing?.tcgMarketUsd ?? null,
      tcgLowUsd: asNum(it.tcgLowUsd) ?? existing?.tcgLowUsd ?? null,
      preferredPriceSource: asStr(it.preferredPriceSource) || existing?.preferredPriceSource || null,
    };
    await db.put('sealedProducts', sp);
    await db.add('sealedCollectionItems', {
      sealedId,
      condition: (asStr(it.condition, 'NM') as CardCondition) || 'NM',
      quantity: Math.max(1, asNum(it.quantity) ?? 1),
      purchasePricePln: Math.max(0, asNum(it.purchasePricePln) ?? 0),
      addedAt: asNum(it.addedAt) ?? Date.now(),
    });
    count++;
  }

  if (Array.isArray(payload.customSets)) {
    const merged = new Map(prefs.customSets.map((cs) => [cs.name.toLowerCase(), cs]));
    for (const cs of payload.customSets) {
      const name = asStr(cs?.name);
      if (name) merged.set(name.toLowerCase(), { name, language: normalizeLangCode(asStr(cs?.language, 'en')) });
    }
    await savePrefs({ ...prefs, customSets: [...merged.values()] });
  }

  await recordTodaySnapshot();
  void syncHistoricalCardmarketPrices();
  return count;
}

// =========================================================================
// Custom Images ZIP (1:1 compatible with Android HiResImageManager)
// =========================================================================

export async function exportCustomImagesZip(): Promise<{ blob: Blob; count: number }> {
  const db = await getDb();
  const cardsObj: Record<string, string> = {};
  const sealedObj: Record<string, string> = {};
  const files: Record<string, Uint8Array> = {};
  let count = 0;

  let cursor = await db.transaction('customImages', 'readonly').store.openCursor();
  while (cursor) {
    const key = String(cursor.key);
    const sep = key.indexOf('|');
    if (sep > 0) {
      const type = key.slice(0, sep);
      const itemId = key.slice(sep + 1);
      const blob = cursor.value;
      const ext = blob.type.includes('png') ? 'png' : blob.type.includes('webp') ? 'webp' : 'jpg';
      const safeName = `${itemId.replace(/[^A-Za-z0-9._-]/g, '_').slice(0, 64)}_${count}.${ext}`;
      const rel = `${type === 'sealed' ? 'sealed' : 'cards'}/${safeName}`;
      if (type === 'sealed') sealedObj[itemId] = rel;
      else cardsObj[itemId] = rel;
      files[rel] = new Uint8Array(await blob.arrayBuffer());
      count++;
    }
    cursor = await cursor.continue();
  }

  files['index.json'] = strToU8(JSON.stringify({ cards: cardsObj, sealed: sealedObj }));
  const zipped = zipSync(files, { level: 1 });
  return { blob: new Blob([new Uint8Array(zipped)], { type: 'application/zip' }), count };
}

export async function importCustomImagesZip(buffer: ArrayBuffer): Promise<number> {
  const entries = unzipSync(new Uint8Array(buffer));
  const indexBytes = entries['index.json'];
  if (!indexBytes) throw new Error('Archiwum ZIP nie zawiera pliku index.json z obrazkami.');
  const indexObj = JSON.parse(strFromU8(indexBytes)) as {
    cards?: Record<string, string>;
    sealed?: Record<string, string>;
  };

  const guessMime = (p: string) => {
    const l = p.toLowerCase();
    if (l.endsWith('.png')) return 'image/png';
    if (l.endsWith('.webp')) return 'image/webp';
    return 'image/jpeg';
  };

  const db = await getDb();
  let count = 0;

  for (const [id, relRaw] of Object.entries(indexObj.cards ?? {})) {
    const rel = relRaw.replace(/\\/g, '/').replace(/^\/+/, '');
    if (!rel || rel.includes('..')) continue;
    const data = entries[rel];
    if (!data) continue;
    await db.put('customImages', new Blob([data.slice().buffer], { type: guessMime(rel) }), `card|${id}`);
    count++;
  }

  for (const [id, relRaw] of Object.entries(indexObj.sealed ?? {})) {
    const rel = relRaw.replace(/\\/g, '/').replace(/^\/+/, '');
    if (!rel || rel.includes('..')) continue;
    const data = entries[rel];
    if (!data) continue;
    await db.put('customImages', new Blob([data.slice().buffer], { type: guessMime(rel) }), `sealed|${id}`);
    count++;
  }

  invalidateMediaCache();
  return count;
}
