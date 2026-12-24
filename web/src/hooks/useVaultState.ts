import { useEffect, useSyncExternalStore } from 'react';
import { repository, VaultStateSnapshot } from '../data/repository';

export function useVaultState(): VaultStateSnapshot {
  const snapshot = useSyncExternalStore(
    (onStoreChange) => repository.subscribe(onStoreChange),
    () => repository.getSnapshot(),
    () => repository.getSnapshot()
  );

  useEffect(() => {
    void repository.init();
  }, []);

  return snapshot;
}
