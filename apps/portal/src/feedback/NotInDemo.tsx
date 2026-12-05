import { Button, Snackbar } from '@mui/material';
import { createContext, useCallback, useContext, useState, type ReactNode } from 'react';

// The shared "Not in this demo" snackbar: every out-of-scope control calls notInDemo().
const NotInDemoContext = createContext<() => void>(() => {});

export function NotInDemoProvider({ children }: { children: ReactNode }) {
  const [open, setOpen] = useState(false);
  const show = useCallback(() => setOpen(true), []);
  const close = () => setOpen(false);
  return (
    <NotInDemoContext.Provider value={show}>
      {children}
      <Snackbar
        open={open}
        onClose={(_, reason) => reason !== 'clickaway' && close()}
        autoHideDuration={4000}
        anchorOrigin={{ vertical: 'bottom', horizontal: 'center' }}
        message="Not in this demo"
        action={
          <Button color="inherit" size="small" onClick={close} sx={{ color: '#90CAF9' }}>
            OK
          </Button>
        }
      />
    </NotInDemoContext.Provider>
  );
}

export function useNotInDemo(): () => void {
  return useContext(NotInDemoContext);
}
