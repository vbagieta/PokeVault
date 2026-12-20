import { useEffect, useRef, useState } from 'preact/hooks';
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

  const [settingsOpen, setSettingsOpen] = useState(false);
  const [customEditor, setCustomEditor] = useState<CustomEditorState | null>(null);
  const [detailTarget, setDetailTarget] = useState<DetailTarget | null>(null);
  const [toastMsg, setToastMsg] = useState<string | null>(null);
  const toastTimer = useRef<number | null>(null);

  useEffect(() => {
    initCore();
    const stopSync = startAutoPriceSync();
    const t1 = window.setTimeout(() => setSplashHiding(true), 450);
    const t2 = window.setTimeout(() => setShowSplash(false), 720);
    return () => {
      stopSync();
      window.clearTimeout(t1);
      window.clearTimeout(t2);
    };
  }, []);

  const showToast = (msg: string) => {
    setToastMsg(msg);
    if (toastTimer.current != null) window.clearTimeout(toastTimer.current);
    toastTimer.current = window.setTimeout(() => setToastMsg(null), 2200);
  };

  const handleNavigate = (next: AppTab) => {
    setSettingsOpen(false);
    setCustomEditor(null);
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
        />
      )}
      {tab === 'sets' && (
        <SetsScreen
          resetTrigger={setsResetTrigger}
          onOpenSettings={() => setSettingsOpen(true)}
          onSelectTarget={setDetailTarget}
        />
      )}
      {tab === 'chart' && <ChartScreen onOpenSettings={() => setSettingsOpen(true)} />}

      <FloatingNavBar
        current={tab}
        onNavigate={handleNavigate}
        hidden={settingsOpen || customEditor != null}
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
          <div className="splash-title">PokéVault</div>
          <div className="splash-spinner" />
        </div>
      )}
    </>
  );
}
