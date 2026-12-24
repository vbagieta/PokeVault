// 1:1 port of Android com.example.scanner.CardScannerMatcher

import { CardCatalogEntity, CardVisualHashEntity } from '../domain/models';
import { colorDistance, hammingDistance, hexToHash64, VisualFingerprint } from './visualHasher';

export interface ScoredCardMatch {
  card: CardCatalogEntity;
  score: number;
  confidencePercent: number;
  numberScore: number;
  nameScore: number;
  visualScore: number;
  bestHamming: number | null;
}

export interface ScanMatchResult {
  topMatches: ScoredCardMatch[];
  isConfidentSingleMatch: boolean;
  detectedNumber: string | null;
  detectedName: string | null;
}

const SLASH_NUMBER_REGEX = /([A-Za-z]{0,4}[0-9OIl|SBDZQ]{1,4})\s*[/\\]\s*([A-Za-z0-9OIl|SBDZQ-]{1,6})/g;
const PROMO_NUMBER_REGEX =
  /\b(SWSH|SVP|MEP|SM|XY|BW|HGSS|DP|NP|WP|PR|PROMO)[\s\-#.*★☆•·]{0,4}([0-9OIl|SBDZQ]{1,4})\b/gi;
const TRAILING_PROMO_REGEX = /\b([0-9OIl|]{1,3})[\s★☆•·]{0,3}PROMO\b/gi;
const ZERO_PADDED_NUMBER_REGEX = /(?<![A-Za-z0-9/\\-])(0[0-9OIl]{2})(?![A-Za-z0-9/\\-])/g;
const STANDALONE_NUMBER_REGEX = /(?<![A-Za-z0-9/\\-])([0-9OIl]{2,3})(?![A-Za-z0-9/\\-])/g;
const COPYRIGHT_YEAR_REGEX = /©?\s*(?:199\d|20[0-3]\d)\b/g;
const ALPHA_PREFIX_DIGITS_REGEX = /^([a-z]+)0*(\d+)$/;
const MIXED_ALNUM_REGEX = /^([A-Z]{1,4})([0-9OIl|SBDZQ]{1,4})$/;

const NOISE_TOKEN_REGEX =
  /\b(?:basic|stage(?:\s*[0-9Il]{1,2})?|restored|trainer|item|supporter|stadium|pok[eé]mon\s*tool|tool|special\s*energy|basic\s*energy|ace\s*spec|future|ancient|rapid\s*strike|single\s*strike|fusion\s*strike|tera)\b/gi;
const EVOLVES_LINE_REGEX = /^(?:evolves\s+from|put\s+.+\s+on\s+the)\b.*$/i;
const HP_ANYWHERE_REGEX = /\b(?:HP\s*[0-9OIl]{1,3}|[0-9OIl]{2,3}\s*HP|HP)\b/gi;
const DIGITS_TAIL_REGEX = /\s+\d{2,3}\s*$/;

export function fixOcrDigits(raw: string): string {
  let out = '';
  const trimmed = raw.trim();
  for (let i = 0; i < trimmed.length; i++) {
    const ch = trimmed[i];
    if (ch === 'O' || ch === 'o' || ch === 'Q' || ch === 'D') out += '0';
    else if (ch === 'I' || ch === 'l' || ch === '|') out += '1';
    else if (ch === 'S') out += '5';
    else if (ch === 'B') out += '8';
    else if (ch === 'Z') out += '2';
    else out += ch.toUpperCase();
  }
  return out;
}

function fixMixedAlphaNumericToken(raw: string): string {
  // Common OCR confusion: leading O/I/l/Q before digits (e.g. "O01/198") is digit 0/1, not a letter prefix
  if (/^[OILQ]\d+$/.test(raw)) return fixOcrDigits(raw);
  const m = MIXED_ALNUM_REGEX.exec(raw);
  if (m) return m[1] + fixOcrDigits(m[2]);
  return fixOcrDigits(raw);
}

export function normalizeNumberToken(raw: string): string {
  return (raw || '').trim().toLowerCase().replace(/\s+/g, '');
}

function normalizePromoCompact(token: string): string {
  const clean = token.replace(/[-\s]/g, '');
  const m = ALPHA_PREFIX_DIGITS_REGEX.exec(clean);
  return m ? `${m[1]}${m[2]}` : clean;
}

export function normalizeName(raw: string): string {
  return (raw || '')
    .trim()
    .toLowerCase()
    .replace(/é/g, 'e')
    .replace(/[^a-z0-9\u3040-\u30ff\u4e00-\u9fff]/g, '');
}

export function levenshtein(a: string, b: string): number {
  if (a === b) return 0;
  if (a.length === 0) return b.length;
  if (b.length === 0) return a.length;

  let prev = new Array<number>(b.length + 1);
  let curr = new Array<number>(b.length + 1);
  for (let j = 0; j <= b.length; j++) prev[j] = j;

  for (let i = 1; i <= a.length; i++) {
    curr[0] = i;
    const ca = a[i - 1];
    for (let j = 1; j <= b.length; j++) {
      const cost = ca === b[j - 1] ? 0 : 1;
      curr[j] = Math.min(curr[j - 1] + 1, prev[j] + 1, prev[j - 1] + cost);
    }
    const tmp = prev;
    prev = curr;
    curr = tmp;
  }
  return prev[b.length];
}

export function extractNumberCandidates(rawBottomText: string): string[] {
  if (!rawBottomText || !rawBottomText.trim()) return [];
  const results = new Set<string>();

  for (const match of rawBottomText.matchAll(SLASH_NUMBER_REGEX)) {
    const leftRaw = match[1].trim().toUpperCase();
    const left = fixMixedAlphaNumericToken(leftRaw);
    const rightRaw = match[2].trim().toUpperCase();
    const hasNonOcrLetter = /[A-Z]/.test(rightRaw) && /[A-NP-Z]/.test(rightRaw.replace(/[OILQ]/g, ''));
    const right = rightRaw.includes('-')
      ? rightRaw
      : hasNonOcrLetter
      ? fixMixedAlphaNumericToken(rightRaw)
      : fixOcrDigits(rightRaw);
    if (/\d/.test(left)) {
      results.add(`${left}/${right}`);
      results.add(left);
    }
  }

  for (const match of rawBottomText.matchAll(PROMO_NUMBER_REGEX)) {
    const prefix = match[1].toUpperCase();
    const num = fixOcrDigits(match[2]);
    if (/\d/.test(num)) {
      if (prefix === 'PROMO') {
        results.add(num);
        results.add(`PROMO ${num}`);
      } else {
        results.add(`${prefix}${num}`);
        results.add(`${prefix} ${num}`);
      }
    }
  }

  for (const match of rawBottomText.matchAll(TRAILING_PROMO_REGEX)) {
    const num = fixOcrDigits(match[1]);
    if (/\d/.test(num)) {
      results.add(num);
      results.add(`PROMO ${num}`);
    }
  }

  const withoutCopyright = rawBottomText.replace(COPYRIGHT_YEAR_REGEX, ' ');

  for (const match of withoutCopyright.matchAll(ZERO_PADDED_NUMBER_REGEX)) {
    const num = fixOcrDigits(match[1]);
    const val = parseInt(num, 10);
    if (!Number.isNaN(val) && val >= 1 && val <= 999) {
      results.add(num);
    }
  }

  if (results.size === 0) {
    for (const match of withoutCopyright.matchAll(STANDALONE_NUMBER_REGEX)) {
      const num = fixOcrDigits(match[1]);
      const val = parseInt(num, 10);
      if (!Number.isNaN(val) && val >= 1 && val <= 999) {
        results.add(num);
      }
    }
  }

  return [...results];
}

export function extractNameCandidates(rawTopText: string): string[] {
  if (!rawTopText || !rawTopText.trim()) return [];
  const cleanedLines: string[] = [];

  for (const rawLine of rawTopText.split(/\r?\n/)) {
    const trimmed = rawLine.trim();
    if (trimmed.length < 2) continue;
    if (EVOLVES_LINE_REGEX.test(trimmed)) continue;

    let cleaned = trimmed.replace(HP_ANYWHERE_REGEX, ' ');
    cleaned = cleaned.replace(NOISE_TOKEN_REGEX, ' ');
    cleaned = cleaned.replace(DIGITS_TAIL_REGEX, '').trim();
    cleaned = cleaned
      .replace(/[^A-Za-z0-9\u3040-\u30ff\u4e00-\u9fff\s'\-.éÉ]/g, ' ')
      .replace(/\s+/g, ' ')
      .trim();

    if (cleaned.length < 3) continue;
    if (/^[\d\s]+$/.test(cleaned)) continue;
    if (EVOLVES_LINE_REGEX.test(cleaned)) continue;
    cleanedLines.push(cleaned);
    if (cleanedLines.length >= 5) break;
  }

  const results = new Set<string>(cleanedLines);
  for (let i = 0; i < cleanedLines.length - 1; i++) {
    const joined = `${cleanedLines[i]} ${cleanedLines[i + 1]}`.trim();
    if (joined.length >= 5 && joined.length <= 36) {
      results.add(joined);
    }
  }
  return [...results];
}

export function extractNameCandidate(rawTopText: string): string | null {
  return extractNameCandidates(rawTopText)[0] ?? null;
}

export function scoreCardNumber(card: CardCatalogEntity, tokens: string[]): number {
  const cardDisp = normalizeNumberToken(card.displayNumber);
  const cardLocal = normalizeNumberToken(card.localId);
  const cardDispCompact = normalizePromoCompact(cardDisp);
  const cardLocalCompact = normalizePromoCompact(cardLocal);
  const cardLocalTrimmed = cardLocal.replace(/^0+/, '') || cardLocal;
  const cardSetCount = card.setCardCount > 0 ? String(card.setCardCount) : '';
  const isPromoCard =
    card.setCardCount === 0 ||
    card.rarity.toLowerCase().includes('promo') ||
    card.setName.toLowerCase().includes('promo');

  let best = 0;
  for (const rawToken of tokens) {
    const token = normalizeNumberToken(rawToken);
    if (!token) continue;
    const tokenCompact = normalizePromoCompact(token);

    if (cardDisp && (token === cardDisp || tokenCompact === cardDispCompact)) {
      best = Math.max(best, 55);
      continue;
    }

    if (
      /[a-z]/.test(tokenCompact) &&
      /\d/.test(tokenCompact) &&
      cardLocalCompact &&
      tokenCompact === cardLocalCompact
    ) {
      best = Math.max(best, 52);
      continue;
    }

    if (token.includes('/') && cardDisp.includes('/')) {
      const [tLeftRaw, tRightRaw] = token.split('/');
      const [cLeftRaw, cRightRaw] = cardDisp.split('/');
      const tLeft = (tLeftRaw || '').replace(/^0+/, '') || '0';
      const tRight = (tRightRaw || '').replace(/^0+/, '') || '0';
      const cLeft = (cLeftRaw || '').replace(/^0+/, '') || '0';
      const cRight = (cRightRaw || '').replace(/^0+/, '') || '0';

      if (tLeft === cLeft && tRight === cRight) {
        best = Math.max(best, 55);
        continue;
      }
      const distFull = levenshtein(token, cardDisp);
      if (distFull === 1) {
        best = Math.max(best, 44);
        continue;
      }
      if (tLeft === cLeft && levenshtein(tRight, cRight) <= 1) {
        best = Math.max(best, 42);
        continue;
      }
      if (tRight === cRight && levenshtein(tLeft, cLeft) <= 1) {
        best = Math.max(best, 34);
        continue;
      }
      if (distFull === 2 && cardDisp.length >= 5) {
        best = Math.max(best, 26);
        continue;
      }
    }

    const isExplicitPromoToken = token.startsWith('promo');
    const cleanBareToken =
      token.replace(/^promo/, '').split('/')[0].replace(/^0+/, '') || token;
    const cardNumericTail = cardLocal.replace(/\D/g, '').replace(/^0+/, '');
    const matchesLocalExact =
      Boolean(cardLocal) && (token === cardLocal || cleanBareToken === cardLocalTrimmed);
    const matchesPromoNumericTail =
      isPromoCard &&
      /^\d+$/.test(cleanBareToken) &&
      Boolean(cardNumericTail) &&
      cleanBareToken === cardNumericTail;

    if (matchesLocalExact || matchesPromoNumericTail) {
      let score = 28;
      if (cardSetCount && token.includes(`/${cardSetCount}`)) score = 46;
      else if (isPromoCard && isExplicitPromoToken) score = 48;
      else if (isPromoCard && matchesLocalExact) score = 42;
      else if (isPromoCard) score = 36;
      best = Math.max(best, score);
      continue;
    }
    if (cardLocalCompact.length >= 4 && levenshtein(tokenCompact, cardLocalCompact) === 1) {
      best = Math.max(best, 34);
    } else if (cardLocal.length >= 3 && levenshtein(token, cardLocal) === 1) {
      best = Math.max(best, 24);
    }
  }
  return best;
}

export function scoreCardName(card: CardCatalogEntity, normalizedQuery: string): number {
  const cardName = normalizeName(card.name);
  if (!cardName) return 0;

  if (cardName === normalizedQuery) return 30;
  if (cardName.startsWith(normalizedQuery) || normalizedQuery.startsWith(cardName)) {
    const ratio =
      Math.min(cardName.length, normalizedQuery.length) /
      Math.max(cardName.length, normalizedQuery.length);
    if (ratio >= 0.6) return 24;
  }
  if (cardName.includes(normalizedQuery) && normalizedQuery.length >= 4) return 20;

  const baseName = normalizeName(card.name.split('(')[0]);
  if (baseName && baseName === normalizedQuery) return 28;

  const maxLen = Math.max(baseName.length, normalizedQuery.length);
  if (maxLen >= 4) {
    const dist = levenshtein(baseName, normalizedQuery);
    const similarity = 1 - dist / maxLen;
    if (similarity >= 0.72) return similarity * 26;
  }
  return 0;
}

interface ParsedHash {
  art: bigint;
  full: bigint;
  color: bigint;
}

export function matchScannedCard(params: {
  rawBottomText: string;
  rawTopText: string;
  fingerprint: VisualFingerprint | null;
  catalogCards: CardCatalogEntity[];
  visualHashes: CardVisualHashEntity[];
}): ScanMatchResult {
  const { rawBottomText, rawTopText, fingerprint, catalogCards, visualHashes } = params;
  if (catalogCards.length === 0) {
    return {
      topMatches: [],
      isConfidentSingleMatch: false,
      detectedNumber: null,
      detectedName: null,
    };
  }

  const numberTokens = extractNumberCandidates(rawBottomText);
  const rawNameCandidates = extractNameCandidates(rawTopText);
  const normalizedNameCandidates = [
    ...new Set(rawNameCandidates.map(normalizeName).filter((s) => s.length >= 3)),
  ];
  const detectedName = rawNameCandidates[0] ?? null;

  const hashByCardId = new Map<string, ParsedHash>();
  for (const h of visualHashes) {
    hashByCardId.set(h.cardId, {
      art: hexToHash64(h.artDHashHex),
      full: hexToHash64(h.fullDHashHex),
      color: hexToHash64(h.colorSignatureHex),
    });
  }
  const cardById = new Map<string, CardCatalogEntity>();
  for (const c of catalogCards) cardById.set(c.cardId, c);

  const candidateIds = new Set<string>();
  const ocrScores = new Map<string, [number, number]>();

  if (numberTokens.length > 0 || normalizedNameCandidates.length > 0) {
    const scoredOcr: [string, number][] = [];
    for (const card of catalogCards) {
      const numScore = numberTokens.length > 0 ? scoreCardNumber(card, numberTokens) : 0;
      let nameScore = 0;
      if (normalizedNameCandidates.length > 0) {
        for (const q of normalizedNameCandidates) {
          const s = scoreCardName(card, q);
          if (s > nameScore) nameScore = s;
        }
      }
      const combined = numScore + nameScore;
      if (combined >= 14) {
        ocrScores.set(card.cardId, [numScore, nameScore]);
        scoredOcr.push([card.cardId, combined]);
      }
    }
    scoredOcr.sort((a, b) => b[1] - a[1]);
    for (let i = 0; i < Math.min(250, scoredOcr.length); i++) {
      candidateIds.add(scoredOcr[i][0]);
    }
  }

  if (fingerprint && visualHashes.length > 0) {
    const topVisual: [string, number][] = [];
    for (const h of visualHashes) {
      if (!cardById.has(h.cardId)) continue;
      const parsed = hashByCardId.get(h.cardId);
      if (!parsed) continue;
      const dArt = hammingDistance(fingerprint.artDHash, parsed.art);
      const dFull = hammingDistance(fingerprint.fullDHash, parsed.full);
      const bestD = Math.min(dArt, dFull);
      if (bestD <= 16) {
        topVisual.push([h.cardId, bestD]);
      }
    }
    topVisual.sort((a, b) => a[1] - b[1]);
    for (let i = 0; i < Math.min(25, topVisual.length); i++) {
      candidateIds.add(topVisual[i][0]);
    }
  }

  if (candidateIds.size === 0) {
    return {
      topMatches: [],
      isConfidentSingleMatch: false,
      detectedNumber: numberTokens[0] ?? null,
      detectedName,
    };
  }

  const finalMatches: ScoredCardMatch[] = [];
  for (const cardId of candidateIds) {
    const card = cardById.get(cardId);
    if (!card) continue;
    const cachedOcr = ocrScores.get(cardId);
    const numScore = cachedOcr
      ? cachedOcr[0]
      : numberTokens.length > 0
      ? scoreCardNumber(card, numberTokens)
      : 0;
    let nameScore = cachedOcr ? cachedOcr[1] : 0;
    if (!cachedOcr && normalizedNameCandidates.length > 0) {
      for (const q of normalizedNameCandidates) {
        const s = scoreCardName(card, q);
        if (s > nameScore) nameScore = s;
      }
    }

    let visualScore = 0;
    let bestHamming: number | null = null;
    let colorDist = 64;
    if (fingerprint) {
      const hash = hashByCardId.get(cardId);
      if (hash) {
        const dArt = hammingDistance(fingerprint.artDHash, hash.art);
        const dFull = hammingDistance(fingerprint.fullDHash, hash.full);
        const bestD = Math.min(dArt, dFull);
        bestHamming = bestD;
        colorDist = colorDistance(fingerprint.colorSignature, hash.color);
        const hashPts = (Math.max(0, 26 - bestD) / 26) * 50;
        const colorPts = (Math.max(0, 20 - colorDist) / 20) * 8;
        visualScore = hashPts + colorPts;
      }
    }

    const lang = card.language.toLowerCase();
    const isJp = lang === 'ja' || lang === 'jp';
    const effectiveNumScore = isJp && numScore >= 35 ? numScore * 1.15 : numScore;

    const hasNumberEvidence = effectiveNumScore >= 32;
    const hasStrongNameEvidence = nameScore >= 24;
    const hasCombinedNameEvidence =
      nameScore >= 18 && (effectiveNumScore >= 20 || (bestHamming !== null && bestHamming <= 22));
    const hasStrongVisualEvidence =
      bestHamming !== null && bestHamming <= 14 && colorDist <= 18 && visualScore >= 28;

    const totalScore = effectiveNumScore + nameScore + visualScore;
    if (
      (hasNumberEvidence ||
        hasStrongNameEvidence ||
        hasCombinedNameEvidence ||
        hasStrongVisualEvidence) &&
      totalScore >= 24
    ) {
      const confidence = Math.max(15, Math.min(99, Math.floor((totalScore / 115) * 100)));
      finalMatches.push({
        card,
        score: totalScore,
        confidencePercent: confidence,
        numberScore: effectiveNumScore,
        nameScore,
        visualScore,
        bestHamming,
      });
    }
  }

  finalMatches.sort((a, b) => b.score - a.score);
  const top1Raw = finalMatches[0];
  const filteredTop =
    top1Raw && top1Raw.score >= 55
      ? finalMatches.filter((m) => m.score >= top1Raw.score * 0.55)
      : finalMatches;
  const top3 = filteredTop.slice(0, 3);

  const top1 = top3[0];
  const top2 = top3[1];
  const isConfident =
    Boolean(top1) && top1.score >= 68 && (!top2 || top1.score - top2.score >= 15);

  return {
    topMatches: top3,
    isConfidentSingleMatch: isConfident,
    detectedNumber: numberTokens[0] ?? null,
    detectedName,
  };
}
