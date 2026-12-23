import { useCallback, useEffect, useRef, useState } from 'preact/hooks';
import {
  initCore,
  startAutoPriceSync,
  type CardCatalogEntity,
  type SealedProductEntity,
} from './core';
import { CardDetailSheet, type DetailTarget } from './ui/components/CardDetailSheet';
import { DesktopSidebar } from './ui/components/DesktopSidebar';
import { FloatingNavBar, type AppTab } from './ui/components/FloatingNavBar';
import { Toast } from './ui/components/Toast';
import { ChartScreen } from './ui/screens/ChartScreen';
import { CollectionScreen } from './ui/screens/CollectionScreen';
import { CustomItemScreen, type CustomItemMode } from './ui/screens/CustomItemScreen';
import { SetsScreen } from './ui/screens/SetsScreen';
import { SettingsScreen } from './ui/screens/SettingsScreen';

interface CustomEditorState {
  mode: CustomItemMode;
  editingCard?: CardCatalogEntity | null;
  editingSealed?: SealedProductEntity | null;
}

export function App() {
  const [showSplash, setShowSplash] = useState(true);
  const [splashHiding, setSplashHiding] = useState(false);

  const [tab, setTab] = useState<AppTab>('collection');
  const [collectionResetTrigger, setCollectionResetTrigger] = useState(0);
  const [setsResetTrigger, setSetsResetTrigger] = useState(0);
  const [navCollapsed, setNavCollapsed] = useState(false);

  const [settingsOpen, setSettingsOpen] = useState(false);
  const [catalogOpen, setCatalogOpen] = useState(false);
  const [closeCatalogSignal, setCloseCatalogSignal] = useState(0);
  const [setOpen, setSetOpen] = useState(false);
  const [closeSetSignal, setCloseSetSignal] = useState(0);
  const [customEditor, setCustomEditor] = useState<CustomEditorState | null>(null);
  const [detailTarget, setDetailTarget] = useState<DetailTarget | null>(null);
  const [toastMsg, setToastMsg] = useState<string | null>(null);
  const toastTimer = useRef<number | null>(null);

  // History back-stack state so a single back gesture/button steps back one layer instead of exiting PWA
  const historyDepthRef = useRef(0);
  const ignorePopRef = useRef(0);
  const stackRef = useRef({
    tab,
    setOpen,
    customEditor,
    settingsOpen,
    catalogOpen,
    detailTarget,
  });
  stackRef.current = { tab, setOpen, customEditor, settingsOpen, catalogOpen, detailTarget };

  const handleSetOpenChanged = useCallback((open: boolean) => setSetOpen(open), []);
  const handleCatalogOpenChange = useCallback((open: boolean) => setCatalogOpen(open), []);
  const handleScrollCollapsedChanged = useCallback((collapsed: boolean) => setNavCollapsed(collapsed), []);

  useEffect(() => {
    initCore();
    const stopSync = startAutoPriceSync();
    const t1 = window.setTimeout(() => setSplashHiding(true), 450);
    const t2 = window.setTimeout(() => setShowSplash(false), 720);

    try {
      window.history.replaceState({ pvRoot: true }, '');
    } catch {
      // ignore in restricted environments
    }

    const onPopState = () => {
      if (ignorePopRef.current > 0) {
        ignorePopRef.current--;
        return;
      }
      historyDepthRef.current = Math.max(0, historyDepthRef.current - 1);
      const s = stackRef.current;
      if (s.detailTarget) {
        setDetailTarget(null);
      } else if (s.catalogOpen) {
        setCloseCatalogSignal((n) => n + 1);
      } else if (s.settingsOpen) {
        setSettingsOpen(false);
      } else if (s.customEditor) {
        setCustomEditor(null);
      } else if (s.setOpen) {
        setCloseSetSignal((n) => n + 1);
      } else if (s.tab !== 'collection') {
        setTab('collection');
        setNavCollapsed(false);
      }
    };

    window.addEventListener('popstate', onPopState);
    return () => {
      stopSync();
      window.removeEventListener('popstate', onPopState);
      window.clearTimeout(t1);
      window.clearTimeout(t2);
    };
  }, []);

  const openDepth =
    (tab !== 'collection' ? 1 : 0) +
    (setOpen ? 1 : 0) +
    (customEditor != null ? 1 : 0) +
    (settingsOpen ? 1 : 0) +
    (catalogOpen ? 1 : 0) +
    (detailTarget != null ? 1 : 0);

  useEffect(() => {
    const cur = historyDepthRef.current;
    if (openDepth > cur) {
      for (let d = cur + 1; d <= openDepth; d++) {
        try {
          window.history.pushState({ pvDepth: d }, '');
        } catch {
          // ignore
        }
      }
      historyDepthRef.current = openDepth;
    } else if (openDepth < cur) {
      const delta = cur - openDepth;
      historyDepthRef.current = openDepth;
      ignorePopRef.current += delta;
      try {
        window.history.go(-delta);
      } catch {
        ignorePopRef.current = Math.max(0, ignorePopRef.current - delta);
      }
    }
  }, [openDepth]);

  const showToast = (msg: string) => {
    setToastMsg(msg);
    if (toastTimer.current != null) window.clearTimeout(toastTimer.current);
    toastTimer.current = window.setTimeout(() => setToastMsg(null), 2200);
  };

  const handleNavigate = (next: AppTab) => {
    setSettingsOpen(false);
    setCatalogOpen(false);
    setCustomEditor(null);
    setNavCollapsed(false);
    if (next === 'sets') {
      setSetsResetTrigger((n) => n + 1);
    } else if (next === 'collection' && tab === 'collection' && !settingsOpen && !customEditor) {
      setCollectionResetTrigger((n) => n + 1);
    }
    setTab(next);
  };

  return (
    <>
      <DesktopSidebar
        current={tab}
        settingsOpen={settingsOpen}
        onNavigate={handleNavigate}
        onOpenSettings={() => setSettingsOpen(true)}
      />

      {/* Main tabbed screens remain mounted cleanly behind overlays */}
      {tab === 'collection' && (
        <CollectionScreen
          resetTrigger={collectionResetTrigger}
          onOpenSettings={() => setSettingsOpen(true)}
          onOpenSets={() => handleNavigate('sets')}
          onOpenCustomAdd={(mode) => setCustomEditor({ mode })}
          onSelectTarget={setDetailTarget}
          onScrollCollapsedChanged={handleScrollCollapsedChanged}
        />
      )}
      {tab === 'sets' && (
        <SetsScreen
          resetTrigger={setsResetTrigger}
          closeSetSignal={closeSetSignal}
          onSetOpenChanged={handleSetOpenChanged}
          onOpenSettings={() => setSettingsOpen(true)}
          onSelectTarget={setDetailTarget}
          onScrollCollapsedChanged={handleScrollCollapsedChanged}
        />
      )}
      {tab === 'chart' && (
        <ChartScreen
          onOpenSettings={() => setSettingsOpen(true)}
          onScrollCollapsedChanged={handleScrollCollapsedChanged}
        />
      )}

      <FloatingNavBar
        current={tab}
        onNavigate={handleNavigate}
        hidden={settingsOpen || customEditor != null}
        collapsed={navCollapsed}
        onExpand={() => setNavCollapsed(false)}
      />

      {customEditor && (
        <CustomItemScreen
          initialMode={customEditor.mode}
          editingCard={customEditor.editingCard}
          editingSealed={customEditor.editingSealed}
          onClose={() => setCustomEditor(null)}
          onOpenSettings={() => setSettingsOpen(true)}
          onToast={showToast}
        />
      )}

      {settingsOpen && (
        <SettingsScreen
          onBack={() => setSettingsOpen(false)}
          onToast={showToast}
          closeCatalogSignal={closeCatalogSignal}
          onCatalogOpenChange={handleCatalogOpenChange}
        />
      )}

      <CardDetailSheet
        target={detailTarget}
        onClose={() => setDetailTarget(null)}
        onEditCustomCard={(card) => setCustomEditor({ mode: 'CARD', editingCard: card })}
        onEditCustomSealed={(sealed) => setCustomEditor({ mode: 'PRODUCT', editingSealed: sealed })}
        onToast={showToast}
      />

      <Toast message={toastMsg} />

      {showSplash && (
        <div className={`splash-screen${splashHiding ? ' splash-screen--hiding' : ''}`}>
          <img src="/PokeVault/pokevault-logo.png" alt="PokéVault" className="splash-logo" />
          <div className="splash-spinner" />
        </div>
      )}
    </>
  );
}
