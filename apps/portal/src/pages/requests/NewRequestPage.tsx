import { Alert, Box, Button, Card, CardContent, Container, Link, Step, StepLabel, Stepper, Typography } from '@mui/material';
import { useCallback, useRef, useState } from 'react';
import { Link as RouterLink, useNavigate } from 'react-router-dom';
import { useApi } from '../../api/ApiProvider';
import { ApiError } from '../../api/client';
import type { components } from '../../api/generated/schema';
import { useSessionState } from '../../auth/session';
import { outcomeOf, SubmitKey } from '../../requests/idempotency';
import { emptyForm, localToday, toBody, validate, type FieldErrors, type WizardForm } from '../../requests/model';
import { useAddressCheck } from './AddressFields';
import { MoveDetails, StartDetails, StopDetails } from './DetailsStep';
import { ReviewStep } from './ReviewStep';
import { REQUEST_TYPE_TITLES } from '../../format/display';
import { TypeStep } from './TypeStep';

type ServiceRequest = components['schemas']['ServiceRequest'];
type Step = 0 | 1 | 2;

const STEPS = ['Request type', 'Details', 'Review & submit'];
const CONFLICT = 'This request was already submitted with different details; start a new request.';
const UNKNOWN = "We couldn't confirm your request went through. RETRY sends the same request safely.";
const EARLIER = 'Your earlier request went through, so this change was not sent. You can follow it from your account overview.';

function AfterSubmitPanel() {
  const steps = [
    'We check the address and dates right away.',
    'Your request goes to our billing system, usually within a minute.',
    "You get an email when it's confirmed, and you can follow every step here.",
  ];
  return (
    <Card variant="outlined" component="aside">
      <CardContent>
        <Typography variant="subtitle1" component="h2" gutterBottom sx={{ fontWeight: 500 }}>What happens after you submit</Typography>
        <Box component="ol" sx={{ pl: 2.5, m: 0 }}>
          {steps.map((s) => <Typography component="li" variant="body2" key={s} sx={{ mb: 1 }}>{s}</Typography>)}
        </Box>
      </CardContent>
    </Card>
  );
}

/**
 * The service request wizard (NIS-10): type, details, review, submit.
 *
 * There is deliberately NO <form> element: Enter in a field must never submit natively, which
 * would put the address and phone in the URL (counsel F1). Every action is an explicit button.
 */
export function NewRequestPage() {
  const state = useSessionState();
  const session = state.status === 'ready' ? state.session : null; // the route guard guarantees ready
  const api = useApi();
  const navigate = useNavigate();

  const [step, setStep] = useState<Step>(0);
  const [form, setForm] = useState<WizardForm>(emptyForm);
  const [showErrors, setShowErrors] = useState(false);
  const [serverErrors, setServerErrors] = useState<FieldErrors>({});
  const [serverAlert, setServerAlert] = useState<string[] | null>(null);
  const [notice, setNotice] = useState<string | null>(null);
  const [authorized, setAuthorized] = useState(false);
  const [submitting, setSubmitting] = useState(false);
  const [submitError, setSubmitError] = useState<string | null>(null);
  const [earlierStored, setEarlierStored] = useState(false);

  // Per wizard instance, never module level (counsel: must not outlive the wizard or the user).
  const submitKey = useRef(new SubmitKey());
  // Set synchronously, so a second click before React re-renders sends nothing.
  const inFlight = useRef(false);

  const check = useAddressCheck(form.startAddress);
  const update = useCallback((patch: Partial<WizardForm>) => {
    setForm((f) => ({ ...f, ...patch }));
    setServerErrors({});
  }, []);

  if (!session || session.accountId === null) return null;
  const { email, accountId } = session;
  const clientErrors = form.type ? validate(form, localToday()) : {};
  const errors = { ...(showErrors ? clientErrors : {}), ...serverErrors };
  const needsCheck = form.type === 'START' || form.type === 'MOVE';

  function go(next: Step) {
    setSubmitError(null);
    setStep(next);
  }

  function continueFromType() {
    setNotice(null);
    if (!form.type) return setShowErrors(true);
    setShowErrors(false);
    go(1);
  }

  function continueToReview() {
    setShowErrors(true);
    setServerAlert(null);
    if (Object.keys(clientErrors).length > 0) return;
    if (needsCheck && check.data?.serviceable !== true) return; // the inline result says why
    go(2);
  }

  function startOver(message: string) {
    submitKey.current = new SubmitKey();
    setForm(emptyForm);
    setAuthorized(false);
    setShowErrors(false);
    setServerErrors({});
    setServerAlert(null);
    setSubmitError(null);
    setNotice(message);
    setStep(0);
  }

  async function submit() {
    if (inFlight.current) return;
    inFlight.current = true;
    setSubmitting(true);
    setSubmitError(null);
    const body = toBody(form);
    const key = submitKey.current.keyFor(JSON.stringify(body));
    try {
      const created = await api.request<ServiceRequest>('POST', '/service-requests', { body, headers: { 'Idempotency-Key': key } });
      navigate(`/requests/${encodeURIComponent(created.id)}`);
    } catch (e) {
      const status = e instanceof ApiError ? e.status : null;
      const outcome = outcomeOf(status);
      const wasPinned = submitKey.current.pinned;
      submitKey.current.settle(outcome);
      if (outcome === 'conflict' && wasPinned) {
        // The earlier body (whose response was lost) WAS stored: starting over would make a second request.
        setEarlierStored(true);
      } else if (outcome === 'conflict') {
        startOver(CONFLICT);
      } else if (status === 422 && e instanceof ApiError) {
        const fieldErrors = Object.fromEntries((e.problem?.errors ?? []).map((x) => [x.pointer, x.message]));
        setServerErrors(fieldErrors);
        setServerAlert(Object.values(fieldErrors).length ? Object.values(fieldErrors) : [e.problem?.detail ?? 'Some fields need attention.']);
        go(1);
      } else if (outcome === 'unknown') {
        setSubmitError(UNKNOWN);
      } else if (status === 429) {
        setSubmitError('Too many requests right now. Wait a moment, then RETRY.');
      } else if (status !== 401) {
        // 401: the client is already sending the user to sign in. 400/403: nothing was created.
        setSubmitError("We couldn't submit your request. RETRY, or go back and check the details.");
      }
    } finally {
      inFlight.current = false;
      setSubmitting(false);
    }
  }

  const back = [
    { label: '← Back to overview', onClick: () => navigate('/overview') },
    { label: '← Change request type', onClick: () => go(0) },
    { label: '← Back to details', onClick: () => go(1) },
  ][step];
  const title = step === 0 ? 'New service request' : step === 2 ? 'Review your request' : REQUEST_TYPE_TITLES[form.type!];
  const detailsProps = { form, update, errors, email, accountId, check };

  return (
    <Container maxWidth="lg" sx={{ my: 4 }}>
      <Link component="button" type="button" onClick={back.onClick} underline="hover" sx={{ mb: 1 }}>{back.label}</Link>
      <Typography variant="h4" component="h1" sx={{ mb: 3 }}>{title}</Typography>
      <Stepper activeStep={step} sx={{ mb: 3, maxWidth: 640 }}>
        {STEPS.map((label) => <Step key={label}><StepLabel>{label}</StepLabel></Step>)}
      </Stepper>
      <Box sx={{ display: 'grid', gap: 3, gridTemplateColumns: { xs: '1fr', md: '2fr 1fr' }, alignItems: 'start' }}>
        <Card>
          <CardContent sx={{ p: 3 }}>
            {notice && <Alert severity="warning" sx={{ mb: 2 }}>{notice}</Alert>}
            {step === 1 && serverAlert && (
              <Alert severity="error" sx={{ mb: 2 }}>
                Some fields need attention.
                <Box component="ul" sx={{ m: 0, pl: 2.5 }}>{serverAlert.map((m) => <li key={m}>{m}</li>)}</Box>
              </Alert>
            )}
            {step === 0 && <TypeStep value={form.type} onChange={(type) => update({ type })} error={showErrors && !form.type} />}
            {step === 1 && form.type === 'START' && <StartDetails {...detailsProps} />}
            {step === 1 && form.type === 'STOP' && <StopDetails {...detailsProps} />}
            {step === 1 && form.type === 'MOVE' && <MoveDetails {...detailsProps} />}
            {step === 2 && (
              <ReviewStep form={form} email={email} accountId={accountId} authorized={authorized} onAuthorized={setAuthorized} onEdit={go} />
            )}
            {step === 2 && submitError && !earlierStored && <Alert severity="error" sx={{ mt: 2 }}>{submitError}</Alert>}
            {earlierStored && (
              <Alert severity="info" sx={{ mt: 2 }} action={<Button color="inherit" size="small" component={RouterLink} to="/overview">Go to overview</Button>}>
                {EARLIER}
              </Alert>
            )}

            <Box sx={{ display: 'flex', justifyContent: 'flex-end', gap: 1, mt: 3 }}>
              {step === 0 && <Button component={RouterLink} to="/overview">Cancel</Button>}
              {step === 0 && <Button variant="contained" onClick={continueFromType}>Continue</Button>}
              {step === 1 && <Button onClick={() => go(0)}>Back</Button>}
              {step === 1 && <Button variant="contained" onClick={continueToReview}>Continue to review</Button>}
              {step === 2 && <Button onClick={() => go(1)} disabled={submitting}>Back</Button>}
              {step === 2 && !earlierStored && (
                <Button variant="contained" onClick={() => void submit()} disabled={!authorized || submitting}>
                  {submitError ? 'Retry' : 'Submit request'}
                </Button>
              )}
            </Box>
          </CardContent>
        </Card>
        <AfterSubmitPanel />
      </Box>
    </Container>
  );
}
