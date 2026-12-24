// 1:1 port of Android MainActivity.kt (3-page pager + FloatingVaultNavBar + overlay stack)

import React, { useCallback, useEffect, useRef, useState } from 'react';
import { FloatingVaultNavBar } from './components/FloatingVaultNavBar';
import { VaultToast } from './components/Controls';
import { DesktopApp } from './desktop/DesktopApp';
import { useIsDesktop } from './hooks/useIsDesktop';
import { useVaultState } from './hooks/useVaultState';
import { ChartScreen } from './screens/ChartScreen';
import { CollectionScreen } from './screens/CollectionScreen';
import { RemoteErasScreen } from './screens/RemoteErasScreen';
import { ScannerScreen } from './screens/ScannerScreen';
import { SetsScreen } from './screens/SetsScreen';
import { SettingsScreen } from './screens/SettingsScreen';

export const App: React.FC = () => {
  const isDesktop = useIsDesktop();
  return isDesktop ? <DesktopApp /> : <MobileApp />;
};

const MobileApp: React.FC = () => {
  const vault = useVaultState();

  const [currentPage, setCurrentPage] = useState(0);
  const [pagerPosition, setPagerPosition] = useState(0);
  const [isDraggingNav, setIsDraggingNav] = useState(false);

  const [collectionResetTrigger, setCollectionResetTrigger] = useState(0);
  const [setsResetTrigger, setSetsResetTrigger] = useState(0);
  const [setsCloseTrigger, setSetsCloseTrigger] = useState(0);
  const [openAddCustomTrigger, setOpenAddCustomTrigger] = useState(0);

  const [isCustomItemEditorOpen, setIsCustomItemEditorOpen] = useState(false);
  const [isSetDetailOpen, setIsSetDetailOpen] = useState(false);
  const [isBarCollapsed, setIsBarCollapsed] = useState(false);
  const [isSearchOpen, setIsSearchOpen] = useState(false);
  const [collectionSearchQuery, setCollectionSearchQuery] = useState('');
  const [setsSearchQuery, setSetsSearchQuery] = useState('');

  const [isSettingsOpen, setIsSettingsOpen] = useState(false);
  const [isRemoteErasOpen, setIsRemoteErasOpen] = useState(false);
  const [isScannerOpen, setIsScannerOpen] = useState(false);

  const [toastMsg, setToastMsg] = useState<string | null>(null);
  const toastTimerRef = useRef<number | null>(null);

  const showToast = useCallback((msg: string) => {
    setToastMsg(msg);
    if (toastTimerRef.current !== null) window.clearTimeout(toastTimerRef.current);
    const isErr = /błąd|nie udało|nieprawidłowy|brak miejsca/i.test(msg);
    toastTimerRef.current = window.setTimeout(() => {
      setToastMsg(null);
      toastTimerRef.current = null;
    }, isErr ? 4200 : 2800);
  }, []);

  useEffect(() => {
    return () => {
      if (toastTimerRef.current !== null) window.clearTimeout(toastTimerRef.current);
    };
  }, []);

  const activeSearchQuery = currentPage === 0 ? collectionSearchQuery : setsSearchQuery;
  const activeSearchPlaceholder =
    currentPage === 0
      ? 'Szukaj w kolekcji…'
      : isSetDetailOpen
      ? 'Szukaj w tym secie…'
      : 'Szukaj setu, karty lub produktu';

  // Close search when entering/leaving set detail (unless jumping from Chart)
  const pendingSetsSearchRef = useRef(false);
  useEffect(() => {
    if (pendingSetsSearchRef.current) return;
    if (setsSearchQuery) setSetsSearchQuery('');
    if (isSearchOpen && currentPage === 1) setIsSearchOpen(false);
    // eslint-disable-next-line react-hooks/exhaustive-deps
  }, [isSetDetailOpen]);

  useEffect(() => {
    setIsBarCollapsed(false);
    if (currentPage === 1 && pendingSetsSearchRef.current) {
      pendingSetsSearchRef.current = false;
    }
    if (currentPage === 2 && !pendingSetsSearchRef.current && isSearchOpen) {
      setIsSearchOpen(false);
    }
  }, [currentPage, isSearchOpen]);

  const selectTab = useCallback(
    (idx: number) => {
      const clamped = Math.max(0, Math.min(2, idx));
      setIsBarCollapsed(false);
      setIsDraggingNav(false);
      if (clamped === 1) {
        setSetsResetTrigger((n) => n + 1);
        setSetsSearchQuery('');
      } else if (clamped === 0 && currentPage === 0) {
        setCollectionResetTrigger((n) => n + 1);
        setCollectionSearchQuery('');
      }
      if (isSearchOpen) setIsSearchOpen(false);
      setCurrentPage(clamped);
      setPagerPosition(clamped);
    },
    [currentPage, isSearchOpen]
  );

  const handleSearchToggle = useCallback(() => {
    if (isSearchOpen) {
      if (currentPage === 0) setCollectionSearchQuery('');
      else setSetsSearchQuery('');
      setIsSearchOpen(false);
    } else {
      setIsBarCollapsed(false);
      if (currentPage === 2) {
        pendingSetsSearchRef.current = true;
        setSetsCloseTrigger((n) => n + 1);
        setSetsSearchQuery('');
        setCurrentPage(1);
        setPagerPosition(1);
        setIsSearchOpen(true);
      } else {
        setIsSearchOpen(true);
      }
    }
  }, [isSearchOpen, currentPage]);

  const openSettings = useCallback(() => {
    setIsSearchOpen(false);
    setIsSettingsOpen(true);
  }, []);

  const openScanner = useCallback(() => {
    setIsSearchOpen(false);
    setIsScannerOpen(true);
  }, []);

  // Keyboard shortcut: Escape closes open search bar
  useEffect(() => {
    const onKey = (e: KeyboardEvent) => {
      if (
        e.key === 'Escape' &&
        isSearchOpen &&
        !isSettingsOpen &&
        !isScannerOpen &&
        !isRemoteErasOpen &&
        !isCustomItemEditorOpen
      ) {
        setIsSearchOpen(false);
      }
    };
    document.addEventListener('keydown', onKey);
    return () => document.removeEventListener('keydown', onKey);
  }, [isSearchOpen, isSettingsOpen, isScannerOpen, isRemoteErasOpen, isCustomItemEditorOpen]);

  const isOverlayPushingMain = isSettingsOpen || isScannerOpen;
  const hideNavBar = isCustomItemEditorOpen || isSettingsOpen || isScannerOpen;

  // Browser back button / iOS Safari edge swipe helper for fullscreen overlays
  const overlayDepthRef = useRef(0);
  const desiredDepth = isRemoteErasOpen ? 2 : isSettingsOpen || isScannerOpen ? 1 : 0;

  useEffect(() => {
    if (desiredDepth > overlayDepthRef.current) {
      for (let i = overlayDepthRef.current; i < desiredDepth; i++) {
        window.history.pushState({ pvOverlay: i + 1 }, '');
      }
      overlayDepthRef.current = desiredDepth;
    } else if (desiredDepth < overlayDepthRef.current) {
      overlayDepthRef.current = desiredDepth;
    }
  }, [desiredDepth]);

  useEffect(() => {
    const onPopState = () => {
      if (isRemoteErasOpen) {
        overlayDepthRef.current = 1;
        setIsRemoteErasOpen(false);
      } else if (isSettingsOpen) {
        overlayDepthRef.current = 0;
        setIsSettingsOpen(false);
      } else if (isScannerOpen) {
        overlayDepthRef.current = 0;
        setIsScannerOpen(false);
      }
    };
    window.addEventListener('popstate', onPopState);
    return () => window.removeEventListener('popstate', onPopState);
  }, [isRemoteErasOpen, isSettingsOpen, isScannerOpen]);

  const trackTranslatePct = -(pagerPosition * (100 / 3));

  return (
    <div className="app-root">
      <div className={`pager-viewport ${isOverlayPushingMain ? 'pushed-back' : ''}`}>
        <div
          className="pager-track"
          style={{
            transform: `translate3d(${trackTranslatePct}%, 0, 0)`,
            transition: isDraggingNav ? 'none' : 'transform 280ms var(--ease-ios)',
          }}
        >
          <div className="pager-page">
            <CollectionScreen
              vault={vault}
              resetTrigger={collectionResetTrigger}
              openAddCustomTrigger={openAddCustomTrigger}
              externalSearchQuery={collectionSearchQuery}
              onScrollCollapsedChanged={(collapsed) => {
                if (currentPage === 0) setIsBarCollapsed(collapsed);
              }}
              onNavigateToSearch={() => selectTab(1)}
              onNavigateToSettings={openSettings}
              onCustomItemEditorOpenChanged={setIsCustomItemEditorOpen}
              onToast={showToast}
            />
          </div>

          <div className="pager-page">
            <SetsScreen
              vault={vault}
              isActivePage={currentPage === 1}
              resetTrigger={setsResetTrigger}
              closeSetTrigger={setsCloseTrigger}
              externalSearchQuery={setsSearchQuery}
              onScrollCollapsedChanged={(collapsed) => {
                if (currentPage === 1) setIsBarCollapsed(collapsed);
              }}
              onSetDetailOpenChanged={setIsSetDetailOpen}
              onNavigateToSettings={openSettings}
              onToast={showToast}
            />
          </div>

          <div className="pager-page">
            <ChartScreen
              vault={vault}
              onNavigateToSettings={openSettings}
              onScrollCollapsedChanged={(collapsed) => {
                if (currentPage === 2) setIsBarCollapsed(collapsed);
              }}
            />
          </div>
        </div>
      </div>

      {!hideNavBar && (
        <FloatingVaultNavBar
          selectedIndex={currentPage}
          pagerPosition={pagerPosition}
          isCollapsed={isBarCollapsed}
          isSetDetailOpen={isSetDetailOpen && currentPage === 1}
          isSearchOpen={isSearchOpen}
          searchQuery={activeSearchQuery}
          searchPlaceholder={activeSearchPlaceholder}
          onSelectIndex={selectTab}
          onDragPosition={(pos) => setPagerPosition(Math.max(0, Math.min(2, pos)))}
          onDragActiveChanged={setIsDraggingNav}
          onExpandFromCollapse={() => setIsBarCollapsed(false)}
          onAddCustomClick={() => setOpenAddCustomTrigger((n) => n + 1)}
          onScannerClick={openScanner}
          onSearchToggle={handleSearchToggle}
          onSearchQueryChange={(q) => {
            if (currentPage === 0) setCollectionSearchQuery(q);
            else setSetsSearchQuery(q);
          }}
          onSearchSubmit={() => {
            // Live search already runs; Enter just blurs input
          }}
        />
      )}

      {isScannerOpen && (
        <ScannerScreen
          vault={vault}
          onBack={() => setIsScannerOpen(false)}
          onNavigateToSettings={openSettings}
          onToast={showToast}
        />
      )}

      {isSettingsOpen && (
        <>
          <SettingsScreen
            vault={vault}
            pushedBack={isRemoteErasOpen}
            onBack={() => {
              setIsRemoteErasOpen(false);
              setIsSettingsOpen(false);
            }}
            onOpenRemoteEras={() => setIsRemoteErasOpen(true)}
            onToast={showToast}
          />
          {isRemoteErasOpen && (
            <RemoteErasScreen
              vault={vault}
              onBack={() => setIsRemoteErasOpen(false)}
              onToast={showToast}
            />
          )}
        </>
      )}

      <VaultToast message={toastMsg} />
    </div>
  );
};
