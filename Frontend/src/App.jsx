import { useEffect, useMemo, useState } from 'react';
import { api } from './api';

const EMAIL_RE = /^[^\s@]+@[^\s@]+\.[^\s@]+$/;
const STRONG_PW_RE = /^(?=.*[a-z])(?=.*[A-Z])(?=.*\d)(?=.*[^A-Za-z0-9]).{8,100}$/;
const USD_TO_INR = 84;

const ROLE_CATALOGUE = {
  APPLICANT: {
    label: 'Applicant',
    tagline: 'Check eligibility, simulate EMIs, and track every underwriting stage transparently.',
    solves: 'Eliminates opaque loan rejections by showing FOIR/DTI limits, ML risk drivers, Prepayment savings, and RBI KFS disclosures before you commit.',
    howToUse: [
      '1. Pick a 1-click Loan Preset (or enter custom Amount, Tenure, Income & Credit Score) in Apply & Simulate.',
      '2. Click "AI Pre-Scan Statement" and "Simulate Schedule" to check stress-tested DTI and ML grade before submitting.',
      '3. Submit your application and track its 4-stage progress (Submitted -> Loan Officer -> Underwriter -> KFS) in My Applications.',
      '4. If a Loan Officer requests documents (DOCUMENT_VERIFICATION), upload GST-3B/ITR/KYC notes right inside your Dossier.',
    ],
    dos: [
      'Verify your Document Readiness Checklist (PAN/KYC, 6-mo Bank Statement, GST/ITR) before submitting.',
      'Keep estimated FOIR/DTI below 43% for smooth stress-test clearance.',
      'Download your RBI Key Fact Statement (KFS) and Credit Data JSON from Profile & Security.',
    ],
    donts: [
      'Do not inflate stated income vs. bank credits or GST filings — Risk Shield flags mismatches automatically.',
      'Do not submit duplicate applications while an active review is in progress.',
      'Do not share your 6-digit Email OTP or JWT session with anyone.',
    ],
    example: 'Example: Request $45,000 for 36 months (Working Capital) with $120,000 annual income & 765 score -> Instant preview shows ~14.1% stressed DTI, AAA Risk Grade (89/100), and $1,348 interest saved with $300/mo prepayment.',
    ctaLabel: 'Use Applicant Portal',
    portal: 'applicant',
  },
  LOAN_OFFICER: {
    label: 'Loan Officer',
    tagline: 'Standardize financial spreading, reconcile GST-Bank-ITR, and draft auditable Credit Memos.',
    solves: 'Cuts manual appraisal time from days to minutes by automating DSCR, ICR, TOL/TNW, circular-trading detection, collateral haircuts, and CERSAI/Title checks.',
    howToUse: [
      '1. Open Underwriting Desk and click "Assign" on a submitted facility, then open its "Dossier".',
      '2. Enter EBITDA, Debt Service, GST Turnover, Bank Credits, ITR Income, Collateral Value, and DPD in the Credit Appraisal panel.',
      '3. Click "Recompute Spreading & Generate Credit Memo" to verify DSCR (>=1.25x), Earnings Quality, LTV, and SMA status.',
      '4. Click "Request Docs" if statements are missing, or "Forward to Underwriter" once the Credit Appraisal Memo (CAM) is ready.',
    ],
    dos: [
      'Always cross-check GST Turnover vs. Bank Credits vs. ITR to catch >15% divergence early.',
      'Verify CERSAI registration and clear property title before forwarding secured deals.',
      'Document every policy exception or covenant clearly in the editable Credit Memo.',
    ],
    donts: [
      'Do not attempt final Approve/Decline — Maker-Checker rules restrict final sanction strictly to Underwriters/Admin.',
      'Do not ignore SMA-1/SMA-2 (31-90 DPD) early warning signals or unperfected liens.',
      'Do not forward incomplete files without requesting missing KYC/bank statements first.',
    ],
    example: 'Example: Enter EBITDA $52,000, Debt Service $14,640, GST $184k vs. Bank $180.5k vs. ITR $182k, Industrial Property $75k -> Engine outputs DSCR 3.47x, ICR 18.57x, RECONCILED_CLEAN (1.9% variance), IC-1 (PRIME), and a ready-to-edit CAM.',
    ctaLabel: 'Open Loan Officer Portal',
    portal: 'staff',
  },
  UNDERWRITER: {
    label: 'Underwriter',
    tagline: 'Run Standard Policy Gates or Deep-Dive Commercial Stress Tests and issue final sanctions.',
    solves: 'Prevents black-box lending by combining Python ML ensemble PDs, 3-scenario DSCR/rate shocks, Basel III ECL/RAROC, and Credit Committee escalation rules.',
    howToUse: [
      '1. Open Underwriting Desk -> Dossier on any UNDER_REVIEW loan forwarded by a Loan Officer.',
      '2. In Underwriter Decision Studio, choose "Standard Review (Core)" for routine files or "Deep-Dive Commercial (Advanced)" for complex deals.',
      '3. Inspect Policy Gates (KYC, Bureau >=680, FOIR <=50%, LTV <=85%, DSCR >=1.25x), Risk-Based APR, and 3-Scenario Stress Matrix.',
      '4. Click "Use Draft as Decision Note", then execute final "Approve", "Decline", or "Auto-Decide" (or escalate >$250k to Committee).',
    ],
    dos: [
      'Use Deep-Dive mode for MSME/Commercial loans to verify -20%/-30% revenue shock resilience.',
      'Verify Credit Committee escalation whenever exposure exceeds $250,000 or >=2 policy deviations exist.',
      'Record clear, defensible rationale in the Decision Note for immutable audit trails.',
    ],
    donts: [
      'Do not rely on AI recommendations without reviewing Policy Gates and Forensic Anomaly signals.',
      'Do not approve loans with HIGH_FRAUD_RISK or unverified GST-Bank-ITR mismatches without justification.',
      'Do not bypass Risk-Based Pricing (Cost of Funds + EL Spread + Capital Charge + Margin).',
    ],
    example: 'Example: On Loan #90002 ($45,000), Deep-Dive checks 6 Policy Gates (all PASS), Python ML Ensemble PD, 3 stress scenarios, RAROC, and generates an auditable Decision Note ready for final Approve.',
    ctaLabel: 'Open Underwriter Portal',
    portal: 'staff',
  },
  ADMIN: {
    label: 'Administrator',
    tagline: 'Govern staff onboarding, RBAC security, JVM/Microservice telemetry, and platform hygiene.',
    solves: 'Maintains strict Maker-Checker governance by gating staff access, removing inactive/bad accounts, and monitoring live Java/Python/GraphQL health.',
    howToUse: [
      '1. Open Admin & Telemetry to review Pending Staff Approvals (Loan Officers & Underwriters).',
      '2. Approve legitimate staff or Reject/Remove unauthorized or inactive accounts.',
      '3. Monitor JVM Memory, Uptime, Risk GraphQL status, and Audit/Loan metrics.',
    ],
    dos: [
      'Verify Employee IDs before approving Loan Officer or Underwriter accounts.',
      'Review reactivation requests sent to intellicreditai.support@gmail.com before restoring access.',
    ],
    donts: [
      'Do not run Reset Non-Admin Data in production unless intentionally wiping test data.',
      'Do not share Sole Admin credentials.',
    ],
    example: 'Example: Approve a newly registered Loan Officer with Employee ID LO-104 so they can immediately sign in and appraise incoming loans.',
    ctaLabel: 'Open Admin Console',
    portal: 'admin',
  },
};

export default function App() {
  const [theme, setTheme] = useState(() => localStorage.getItem('intellicredit_theme') || 'dark');
  const [currency, setCurrency] = useState(() => localStorage.getItem('intellicredit_currency') || 'USD');
  const [auth, setAuth] = useState(() => {
    try {
      const saved = sessionStorage.getItem('intellicredit_auth');
      return saved ? JSON.parse(saved) : null;
    } catch {
      return null;
    }
  });
  const [authMode, setAuthMode] = useState('login');
  const [portalType, setPortalType] = useState('applicant');
  const [authModalOpen, setAuthModalOpen] = useState(false);
  const [staffRole, setStaffRole] = useState('LOAN_OFFICER');
  const [employeeId, setEmployeeId] = useState('');
  const [fullName, setFullName] = useState('');
  const [email, setEmail] = useState('');
  const [password, setPassword] = useState('');
  const [showPassword, setShowPassword] = useState(false);
  const [phoneNumber, setPhoneNumber] = useState('');
  const [city, setCity] = useState('');
  const [employmentType, setEmploymentType] = useState('Salaried');
  const [panNumber, setPanNumber] = useState('');
  const [otp, setOtp] = useState('');
  const [otpSent, setOtpSent] = useState(false);
  const [authInfo, setAuthInfo] = useState('');
  const [reactivateReason, setReactivateReason] = useState('');
  const [error, setError] = useState('');
  const [notice, setNotice] = useState('');
  const [busy, setBusy] = useState(false);
  const [busySubmit, setBusySubmit] = useState(false);
  const [busyPolicy, setBusyPolicy] = useState(false);
  const [feedbackList, setFeedbackList] = useState([]);
  const [fbForm, setFbForm] = useState({ authorName: '', authorRole: 'Reviewer', rating: 5, comment: '' });
  const [fbBusy, setFbBusy] = useState(false);
  const [fbNotice, setFbNotice] = useState('');
  const [activeTab, setActiveTab] = useState('apply');

  const [loans, setLoans] = useState([]);
  const [page, setPage] = useState(0);
  const [totalPages, setTotalPages] = useState(1);
  const [summary, setSummary] = useState(null);
  const [analytics, setAnalytics] = useState(null);
  const [gqlSnapshot, setGqlSnapshot] = useState(null);
  const [decisionNoteInput, setDecisionNoteInput] = useState('');
  const [officers, setOfficers] = useState([]);
  const [users, setUsers] = useState([]);
  const [pendingStaff, setPendingStaff] = useState([]);
  const [telemetry, setTelemetry] = useState(null);
  const [marketRates, setMarketRates] = useState(null);
  const [coachInput, setCoachInput] = useState({ scoreBoost: 45, dtiReductionPct: 8, incomeGrowthPct: 12 });
  const [coachResult, setCoachResult] = useState(null);
  const [coachBusy, setCoachBusy] = useState(false);
  const [statementInput, setStatementInput] = useState('Verified annual gross salary $125,000. On-time EMI track record, zero late payments.');
  const [statementResult, setStatementResult] = useState(null);
  const [kycInput, setKycInput] = useState({ pan: 'ABCDE1234F', aadhaar: '999941057058' });
  const [kycResult, setKycResult] = useState(null);
  const [extraMonthly, setExtraMonthly] = useState(250);
  const [prepayResult, setPrepayResult] = useState(null);
  const [playgroundCo, setPlaygroundCo] = useState(null);
  const [staffForm, setStaffForm] = useState({ fullName: '', email: '', password: '', role: 'LOAN_OFFICER', phoneNumber: '', city: '', employeeId: '' });
  const [statusFilter, setStatusFilter] = useState('');
  const [selectedLoan, setSelectedLoan] = useState(null);
  const [riskSim, setRiskSim] = useState(null);
  const [mlIntel, setMlIntel] = useState(null);
  const [rbiKfs, setRbiKfs] = useState(null);
  const [counterOffer, setCounterOffer] = useState(null);
  const [appraisalData, setAppraisalData] = useState(null);
  const [appraisalForm, setAppraisalForm] = useState({
    ebitdaUsd: 70000,
    annualDebtServiceUsd: 16000,
    annualInterestExpenseUsd: 3500,
    totalOutsideLiabilitiesUsd: 55000,
    tangibleNetWorthUsd: 90000,
    gstTurnoverUsd: 240000,
    bankCreditsUsd: 234000,
    itrIncomeUsd: 238000,
    collateralType: 'MACHINERY',
    collateralMarketValueUsd: 50000,
    cersaiRegistered: true,
    titleClear: true,
    overdueDays: 0,
    deviationNotes: '',
    covenantNotes: 'Maintain DSCR >= 1.25x & submit quarterly GST-3B',
  });
  const [editableMemo, setEditableMemo] = useState('');
  const [workbenchMode, setWorkbenchMode] = useState('DEEP_DIVE');
  const [workbenchData, setWorkbenchData] = useState(null);
  const [workbenchForm, setWorkbenchForm] = useState({
    kycVerified: true,
    incomeDocsVerified: true,
    bankStatementVerified: true,
    sectorName: 'Precision Manufacturing & MSME',
    borrowerGroupExposureUsd: 45000,
    deviationJustification: '',
  });
  const [workbenchBusy, setWorkbenchBusy] = useState(false);
  const [applicantDocsText, setApplicantDocsText] = useState('');
  const [applicantDocsBusy, setApplicantDocsBusy] = useState(false);
  const [readinessChecklist, setReadinessChecklist] = useState({
    kyc: true,
    bankStmt: true,
    gstItr: true,
    collateral: false,
  });
  const [auditLogs, setAuditLogs] = useState([]);
  const [simulation, setSimulation] = useState(null);
  const [gqlSim, setGqlSim] = useState(null);
  const [previewMl, setPreviewMl] = useState(null);
  const [liveEvents, setLiveEvents] = useState([]);
  const [sseConnected, setSseConnected] = useState(false);

  const [form, setForm] = useState({
    requestedAmount: '35000',
    termMonths: '36',
    loanPurpose: 'SME Equipment Expansion',
    annualIncome: '115000',
    creditScore: '745',
    documentText: 'Verified annual gross income $115,000. Existing monthly debt $1,200. Zero late payments in 5 years.',
  });

  const [policyQuestion, setPolicyQuestion] = useState('What is the minimum credit score and DTI policy?');
  const [policyAnswer, setPolicyAnswer] = useState(null);
  const [newPolicy, setNewPolicy] = useState({ title: '', sourceReference: '', content: '' });
  const [pwModalOpen, setPwModalOpen] = useState(false);
  const [pwForm, setPwForm] = useState({ currentPassword: '', newPassword: '' });
  const [profileData, setProfileData] = useState(null);
  const [profileForm, setProfileForm] = useState({ fullName: '', phoneNumber: '', city: '', employmentType: 'Salaried', panNumber: '' });
  const [profileBusy, setProfileBusy] = useState(false);
  const [preScanResult, setPreScanResult] = useState(null);
  const [preScanBusy, setPreScanBusy] = useState(false);
  const [liveRates, setLiveRates] = useState(null);
  const [catalogueRole, setCatalogueRole] = useState('APPLICANT');
  const [roleGuideOpen, setRoleGuideOpen] = useState(false);
  const [lifecycle, setLifecycle] = useState(null);
  const [eSignName, setESignName] = useState('');
  const [kfsAcceptedBox, setKfsAcceptedBox] = useState(true);
  const [disbForm, setDisbForm] = useState({ bankAccount: '123456789012', ifscCode: 'HDFC0001234', preDisbursalConditionsMet: true });
  const [payForm, setPayForm] = useState({ amount: '1500', paymentType: 'EMI' });
  const [coAppForm, setCoAppForm] = useState({ fullName: '', relation: 'CO_APPLICANT', pan: '', creditScore: 735, consentGiven: true });
  const [committeeForm, setCommitteeForm] = useState({ vote: 'APPROVE', rationale: '' });
  const [dpdForm, setDpdForm] = useState({ daysPastDue: 0, notes: 'Account current' });
  const [consents, setConsents] = useState([]);
  const [grievances, setGrievances] = useState([]);
  const [grievanceForm, setGrievanceForm] = useState({ subject: '', description: '' });
  const [modelMonitoring, setModelMonitoring] = useState(null);
  const [tmEvents, setTmEvents] = useState({ salaryDrops20: true, rateRises2: true, seasonalDip: false });
  const [tmResult, setTmResult] = useState(null);
  const [heartbeatResult, setHeartbeatResult] = useState(null);
  const [devilsAdvocate, setDevilsAdvocate] = useState(null);
  const [evidenceMemo, setEvidenceMemo] = useState(null);
  const [selectedEvidence, setSelectedEvidence] = useState(null);
  const [pathApproval, setPathApproval] = useState(null);
  const [moneyTrail, setMoneyTrail] = useState(null);
  const [voiceLang, setVoiceLang] = useState('en');
  const [voiceQuestion, setVoiceQuestion] = useState('');
  const [voiceGuideRes, setVoiceGuideRes] = useState(null);
  const [existingMonthlyDebt, setExistingMonthlyDebt] = useState('500');
  const [whatIfResult, setWhatIfResult] = useState(null);
  const [nlpRiskResult, setNlpRiskResult] = useState(null);

  const isStaff = auth && ['LOAN_OFFICER', 'UNDERWRITER', 'ADMIN'].includes(auth.role);
  const canManagePolicies = auth && ['UNDERWRITER', 'ADMIN'].includes(auth.role);
  const canDecide = auth && ['UNDERWRITER', 'ADMIN'].includes(auth.role);
  const isAdmin = auth && auth.role === 'ADMIN';

  const authErrors = useMemo(() => {
    const errs = {};
    if (authMode === 'register' && fullName.trim().length < 2) {
      errs.fullName = 'Full name must be at least 2 characters.';
    }
    if (!email.trim()) {
      errs.email = 'Email is required.';
    } else if (!EMAIL_RE.test(email.trim())) {
      errs.email = 'Enter a valid email address.';
    }
    if (!password) {
      errs.password = 'Password is required.';
    } else if ((authMode === 'register' || authMode === 'forgot') && !STRONG_PW_RE.test(password)) {
      errs.password = 'Use 8+ chars with uppercase, lowercase, number & symbol.';
    }
    if ((authMode === 'register' || authMode === 'forgot') && otpSent && !/^\d{6}$/.test(otp.trim())) {
      errs.otp = 'Enter the 6-digit OTP sent to your email.';
    }
    return errs;
  }, [authMode, fullName, email, password, otp, otpSent]);

  const loanValidation = useMemo(() => {
    const errs = {};
    const amount = Number(form.requestedAmount);
    const term = Number(form.termMonths);
    const income = Number(form.annualIncome);
    const score = Number(form.creditScore);

    if (!form.loanPurpose || form.loanPurpose.trim().length < 3 || form.loanPurpose.trim().length > 120) {
      errs.loanPurpose = 'Purpose must be 3–120 characters.';
    }
    if (!Number.isFinite(amount) || amount < 1000 || amount > 5000000) {
      errs.requestedAmount = 'Amount must be $1,000 – $5,000,000.';
    }
    if (!Number.isInteger(term) || term < 6 || term > 360) {
      errs.termMonths = 'Term must be 6–360 months.';
    }
    if (!Number.isFinite(income) || income < 1000 || income > 50000000) {
      errs.annualIncome = 'Annual income must be at least $1,000.';
    }
    if (!Number.isInteger(score) || score < 300 || score > 850) {
      errs.creditScore = 'Credit score must be 300–850.';
    }
    if (form.documentText && form.documentText.length > 5000) {
      errs.documentText = 'Supporting financial statement must be under 5,000 characters.';
    }

    let estMonthly = 0;
    let estDti = 0;
    if (amount >= 1000 && term >= 6 && income >= 1000 && score >= 300) {
      const rate = score >= 740 ? 0.065 : score >= 680 ? 0.095 : 0.145;
      const r = rate / 12;
      const factor = Math.pow(1 + r, term);
      estMonthly = (amount * r * factor) / Math.max(1e-9, factor - 1);
      estDti = (estMonthly / (income / 12)) * 100;
    }

    return { errs, valid: Object.keys(errs).length === 0, estMonthly, estDti };
  }, [form]);

  const persistAuth = (session) => {
    setAuth(session);
    if (session) {
      sessionStorage.setItem('intellicredit_auth', JSON.stringify(session));
    } else {
      sessionStorage.removeItem('intellicredit_auth');
    }
  };

  const handleSignOut = async () => {
    try {
      if (auth?.token) {
        await api.logout(auth.token, auth.refreshToken);
      }
    } catch {
      // Clear local session regardless
    }
    persistAuth(null);
    setSelectedLoan(null);
    setPwModalOpen(false);
    setNotice('');
  };

  const handleChangePassword = async (e) => {
    e.preventDefault();
    setError('');
    setNotice('');
    try {
      await api.changePassword(pwForm.currentPassword, pwForm.newPassword, auth.token);
      setPwForm({ currentPassword: '', newPassword: '' });
      setPwModalOpen(false);
      setNotice('Password updated successfully.');
    } catch (err) {
      setError(err.message);
    }
  };

  const loadLoans = async (session = auth, filter = statusFilter, targetPage = page) => {
    if (!session) return;
    try {
      const staff = ['LOAN_OFFICER', 'UNDERWRITER', 'ADMIN'].includes(session.role);
      const loansPromise = staff
        ? api.listLoans(session.token, filter, targetPage)
        : api.listMyLoans(session.token, targetPage);

      const tasks = [loansPromise];
      if (staff) {
        tasks.push(
          api.getSummary(session.token).catch(() => null),
          api.getAnalytics(session.token).catch(() => null),
          api.listOfficers(session.token).catch(() => [])
        );
        api.fetchGraphQlRiskSnapshot().then(setGqlSnapshot).catch(() => {});
      }
      if (session.role === 'ADMIN') {
        tasks.push(
          api.listUsers(session.token).catch(() => []),
          api.listPendingStaff(session.token).catch(() => []),
          api.getTelemetry(session.token).catch(() => null)
        );
      }

      const results = await Promise.all(tasks);
      const data = results[0];
      setLoans(data.content || []);
      setTotalPages(Math.max(1, data.totalPages || 1));

      let idx = 1;
      if (staff) {
        if (results[idx]) setSummary(results[idx]);
        if (results[idx + 1]) setAnalytics(results[idx + 1]);
        if (results[idx + 2]) setOfficers(results[idx + 2]);
        idx += 3;
      }
      if (session.role === 'ADMIN') {
        if (results[idx]) setUsers(results[idx]);
        if (results[idx + 1]) setPendingStaff(results[idx + 1]);
        if (results[idx + 2]) setTelemetry(results[idx + 2]);
      }
    } catch (e) {
      if (e.message.includes('401') && session.refreshToken) {
        try {
          const refreshed = await api.refresh(session.refreshToken);
          persistAuth(refreshed);
          return;
        } catch {
          persistAuth(null);
        }
      } else if (e.message.includes('401')) {
        persistAuth(null);
      }
      setError(e.message);
    }
  };

  useEffect(() => {
    document.documentElement.setAttribute('data-theme', theme);
    localStorage.setItem('intellicredit_theme', theme);
  }, [theme]);

  const toggleTheme = () => setTheme((t) => (t === 'dark' ? 'light' : 'dark'));
  const toggleCurrency = () =>
    setCurrency((c) => {
      const next = c === 'USD' ? 'INR' : 'USD';
      localStorage.setItem('intellicredit_currency', next);
      return next;
    });
  const formatMoney = (usdAmount) => {
    const n = Number(usdAmount || 0);
    if (currency === 'INR') {
      return `₹${Math.round(n * USD_TO_INR).toLocaleString('en-IN')}`;
    }
    return `$${n.toLocaleString('en-US')}`;
  };

  useEffect(() => {
    if (auth) loadLoans(auth, statusFilter, page);
  }, [auth, statusFilter, page]);

  useEffect(() => {
    api.listFeedback().then(setFeedbackList).catch(() => {});
    api.getMarketRates().then(setMarketRates).catch(() => {});
  }, []);

  const handleFeedbackSubmit = async (e) => {
    e.preventDefault();
    setFbNotice('');
    if (fbForm.authorName.trim().length < 2 || fbForm.comment.trim().length < 4) return;
    setFbBusy(true);
    try {
      const saved = await api.submitFeedback(fbForm);
      setFeedbackList((prev) => [saved, ...prev].slice(0, 10));
      setFbForm({ authorName: '', authorRole: 'Reviewer', rating: 5, comment: '' });
      setFbNotice('Thank you! Your feedback has been saved.');
    } catch (err) {
      setFbNotice(err.message);
    } finally {
      setFbBusy(false);
    }
  };

  useEffect(() => {
    if (!auth || !['LOAN_OFFICER', 'UNDERWRITER', 'ADMIN'].includes(auth.role)) return;
    const controller = new AbortController();

    (async () => {
      try {
        const res = await fetch('/api/stream/events', {
          headers: { Authorization: `Bearer ${auth.token}` },
          signal: controller.signal,
        });
        if (!res.ok || !res.body) return;
        setSseConnected(true);
        const reader = res.body.getReader();
        const decoder = new TextDecoder();
        let buffer = '';
        while (true) {
          const { value, done } = await reader.read();
          if (done) break;
          buffer += decoder.decode(value, { stream: true });
          const chunks = buffer.split('\n\n');
          buffer = chunks.pop() || '';
          for (const chunk of chunks) {
            const dataLine = chunk.split('\n').find((l) => l.startsWith('data:'));
            if (!dataLine) continue;
            const payload = dataLine.slice(5).trim();
            if (payload.startsWith('{')) {
              const evt = JSON.parse(payload);
              setLiveEvents((prev) => [evt, ...prev].slice(0, 8));
              loadLoans(auth, statusFilter, page);
            }
          }
        }
      } catch {
        setSseConnected(false);
      }
    })();

    return () => {
      setSseConnected(false);
      controller.abort();
    };
  }, [auth]);

  const handleSendOtp = async () => {
    setError('');
    setAuthInfo('');
    if (!EMAIL_RE.test(email.trim())) {
      setError('Enter a valid email address first.');
      return;
    }
    setBusy(true);
    try {
      if (authMode === 'register') {
        await api.sendRegisterOtp({ email: email.trim(), fullName: fullName.trim() });
        setAuthInfo(`Verification OTP sent to ${email.trim()}. Check your inbox (valid 5 minutes).`);
      } else {
        await api.forgotPassword(email.trim());
        setAuthInfo(`Password reset OTP sent to ${email.trim()}. Check your inbox (valid 5 minutes).`);
      }
      setOtpSent(true);
    } catch (err) {
      setError(err.message);
    } finally {
      setBusy(false);
    }
  };

  const handleAuthSubmit = async (e) => {
    e.preventDefault();
    setError('');
    setNotice('');
    setAuthInfo('');
    if (Object.keys(authErrors).length > 0) return;
    if ((authMode === 'register' || authMode === 'forgot') && !otpSent) {
      await handleSendOtp();
      return;
    }
    setBusy(true);
    try {
      if (authMode === 'login') {
        const res = await api.login(email.trim(), password);
        persistAuth(res);
        setAuthModalOpen(false);
      } else if (authMode === 'register' && portalType === 'staff') {
        const res = await api.registerStaff({
          fullName: fullName.trim(),
          email: email.trim(),
          password,
          role: staffRole,
          phoneNumber: phoneNumber.trim(),
          city: city.trim(),
          employeeId: employeeId.trim().toUpperCase(),
          otp: otp.trim(),
        });
        setAuthMode('login');
        setOtp('');
        setOtpSent(false);
        setAuthInfo(res.message || 'Staff account requested! Awaiting Sole Admin approval before you can sign in.');
      } else if (authMode === 'register') {
        const res = await api.register({
          fullName: fullName.trim(),
          email: email.trim(),
          password,
          phoneNumber: phoneNumber.trim(),
          city: city.trim(),
          employmentType,
          panNumber: panNumber.trim().toUpperCase(),
          otp: otp.trim(),
        });
        persistAuth(res);
        setAuthModalOpen(false);
      } else if (authMode === 'forgot') {
        await api.resetPassword({
          email: email.trim(),
          otp: otp.trim(),
          newPassword: password,
        });
        setAuthMode('login');
        setOtp('');
        setOtpSent(false);
        setPassword('');
        setAuthInfo('Password reset successful! Sign in with your new password.');
      }
    } catch (err) {
      setError(err.message);
    } finally {
      setBusy(false);
    }
  };

  const handleCreateLoan = async (e) => {
    e.preventDefault();
    setError('');
    setNotice('');
    if (!loanValidation.valid) return;
    setBusySubmit(true);
    try {
      const idempotencyKey = crypto.randomUUID ? crypto.randomUUID() : String(Date.now());
      const created = await api.createLoan(
        {
          requestedAmount: Number(form.requestedAmount),
          termMonths: Number(form.termMonths),
          loanPurpose: form.loanPurpose.trim(),
          annualIncome: Number(form.annualIncome),
          creditScore: Number(form.creditScore),
          documentText: form.documentText,
        },
        auth.token,
        idempotencyKey
      );
      setLoans((prev) => [created, ...prev]);
      setNotice(`Credit application #${created.id} submitted — Credit Index ${created.intelliScore}/100 (${created.riskGrade}).`);
      setActiveTab('loans');
      loadLoans();
    } catch (err) {
      setError(err.message);
    } finally {
      setBusySubmit(false);
    }
  };

  const handleSimulateLoan = async () => {
    setError('');
    if (!loanValidation.valid) return;
    const payload = {
      requestedAmount: Number(form.requestedAmount),
      termMonths: Number(form.termMonths),
      loanPurpose: form.loanPurpose.trim(),
      annualIncome: Number(form.annualIncome),
      creditScore: Number(form.creditScore),
      documentText: form.documentText,
    };
    try {
      const [sim, mc, ml] = await Promise.all([
        api.simulateLoan(payload, auth.token),
        api.simulateGraphQlRisk({
          requestedAmount: Number(form.requestedAmount),
          annualIncome: Number(form.annualIncome),
          creditScore: Number(form.creditScore),
          termMonths: Number(form.termMonths),
          fraudRiskScore: 0,
          purpose: form.loanPurpose.trim(),
        }).catch(() => null),
        api.previewMlIntelligence(payload, auth.token).catch(() => null),
      ]);
      setSimulation(sim);
      setGqlSim(mc);
      setPreviewMl(ml);
    } catch (err) {
      setError(err.message);
    }
  };

  const handleAnalyze = async (loan) => {
    setError('');
    setNotice('');
    setBusy(true);
    setSelectedLoan({ ...loan, aiSummary: '' });
    try {
      const res = await fetch(`/api/ai/loans/${loan.id}/analyze/stream`, {
        method: 'POST',
        headers: {
          'Content-Type': 'application/json',
          Authorization: `Bearer ${auth.token}`,
        },
        body: JSON.stringify({ documentText: loan.aiExtractedData || form.documentText }),
      });
      if (!res.ok || !res.body) {
        throw new Error(`AI Brief stream failed (${res.status})`);
      }
      const reader = res.body.getReader();
      const decoder = new TextDecoder();
      let buffer = '';
      while (true) {
        const { value, done } = await reader.read();
        if (done) break;
        buffer += decoder.decode(value, { stream: true });
        const events = buffer.split('\n\n');
        buffer = events.pop() || '';
        for (const evtText of events) {
          const lines = evtText.split('\n');
          const eventName = (lines.find((l) => l.startsWith('event:')) || '').slice(6).trim();
          const data = lines.filter((l) => l.startsWith('data:')).map((l) => l.slice(5)).join('\n');
          if (eventName === 'token') {
            setSelectedLoan((prev) => (prev ? { ...prev, aiSummary: (prev.aiSummary || '') + data } : prev));
          }
        }
      }
      setNotice(`Executive underwriting brief generated for #${loan.id}.`);
      await loadLoans();
    } catch (err) {
      setError(err.message);
    } finally {
      setBusy(false);
    }
  };

  const handleDecision = async (loanId, status, customNote) => {
    setError('');
    setNotice('');
    try {
      const note = (customNote ?? decisionNoteInput).trim() || `${status} by ${auth.role}`;
      const updated = await api.decideLoan(loanId, status, note, auth.token);
      setSelectedLoan(updated);
      setDecisionNoteInput('');
      setNotice(`Application #${loanId} marked as ${status}.`);
      await loadLoans();
    } catch (err) {
      setError(err.message);
    }
  };

  const handleAutoDecide = async (loanId) => {
    setError('');
    setNotice('');
    setBusy(true);
    try {
      const updated = await api.autoDecideLoan(loanId, auth.token);
      setSelectedLoan(updated);
      setNotice(`Auto-Underwrite completed for #${loanId}: ${updated.status}.`);
      await loadLoans();
    } catch (err) {
      setError(err.message);
    } finally {
      setBusy(false);
    }
  };

  const handleCancelLoan = async (loanId) => {
    setError('');
    setNotice('');
    try {
      const updated = await api.cancelLoan(loanId, auth.token);
      setSelectedLoan(updated);
      setNotice(`Application #${loanId} withdrawn.`);
      await loadLoans();
    } catch (err) {
      setError(err.message);
    }
  };

  const handleExportCsv = () => {
    if (!loans.length) return;
    const headers = ['ID', 'Applicant', 'Purpose', 'Amount', 'TermMonths', 'CreditIndex', 'RiskTier', 'APR', 'DTI', 'FraudVerdict', 'Status'];
    const rows = loans.map((l) => [
      l.id,
      `"${(l.applicantName || '').replace(/"/g, '""')}"`,
      `"${(l.loanPurpose || '').replace(/"/g, '""')}"`,
      l.requestedAmount,
      l.termMonths,
      l.intelliScore,
      l.riskGrade,
      l.recommendedApr,
      l.estimatedDtiPercent,
      l.fraudVerdict,
      l.status,
    ]);
    const csv = [headers.join(','), ...rows.map((r) => r.join(','))].join('\n');
    const blob = new Blob([csv], { type: 'text/csv;charset=utf-8;' });
    const url = URL.createObjectURL(blob);
    const a = document.createElement('a');
    a.href = url;
    a.download = `intellicredit-portfolio-${new Date().toISOString().slice(0, 10)}.csv`;
    a.click();
    URL.revokeObjectURL(url);
  };

  const handleInspect = async (loan) => {
    setSelectedLoan(loan);
    setRiskSim(null);
    setMlIntel(null);
    setRbiKfs(null);
    setCounterOffer(null);
    try {
      const [logs, ml, kfs, co, lc] = await Promise.all([
        api.getAuditLogs(loan.id, auth.token),
        api.getLoanMlIntelligence(loan.id, auth.token).catch(() => null),
        api.getRbiKfs(loan.id, auth.token).catch(() => null),
        api.getCounterOffer(loan.id, auth.token).catch(() => null),
        api.getLifecycle(loan.id, auth.token).catch(() => null),
      ]);
      setAuditLogs(logs);
      setMlIntel(ml);
      setRbiKfs(kfs);
      setCounterOffer(co);
      setLifecycle(lc);
      setESignName(auth.fullName || '');
      if (isStaff) {
        const [sim, appRes, wbRes] = await Promise.all([
          api.getRiskSimulation(loan.id, auth.token),
          api.getAppraisal(loan.id, auth.token).catch(() => null),
          canDecide ? api.getUnderwriterWorkbench(loan.id, workbenchMode, auth.token).catch(() => null) : Promise.resolve(null),
        ]);
        setRiskSim(sim);
        if (appRes?.report) {
          setAppraisalData(appRes.report);
          setEditableMemo(appRes.report.creditMemoDraft || '');
          if (appRes.defaults) {
            setAppraisalForm((prev) => ({ ...prev, ...appRes.defaults }));
          }
        }
        if (wbRes) {
          setWorkbenchData(wbRes);
          setWorkbenchForm((prev) => ({ ...prev, borrowerGroupExposureUsd: Number(loan.requestedAmount) || prev.borrowerGroupExposureUsd }));
        }
      }
    } catch (err) {
      setError(err.message);
    }
  };

  const handleDownloadKfs = () => {
    if (!selectedLoan) return;
    const lines = [
      `INTELLICREDIT AI — UNDERWRITING DOSSIER & RBI KEY FACT STATEMENT (KFS)`,
      `Reference: #${selectedLoan.id} | Status: ${selectedLoan.status} | Date: ${new Date().toISOString()}`,
      `Applicant: ${selectedLoan.applicantName} (${selectedLoan.applicantEmail})`,
      `Purpose: ${selectedLoan.loanPurpose}`,
      `Requested Principal: ${formatMoney(selectedLoan.requestedAmount)} | Tenure: ${selectedLoan.termMonths} months`,
      `Credit Index: ${selectedLoan.intelliScore}/100 (${selectedLoan.riskGrade}) | APR: ${selectedLoan.recommendedApr}% | FOIR/DTI: ${selectedLoan.estimatedDtiPercent}%`,
      ...(rbiKfs ? [
        `--- RBI KFS (INR) ---`,
        `CIBIL Band: ${rbiKfs.cibilBand} | PSL: ${rbiKfs.pslCategory}`,
        `Principal (INR): ₹${Number(rbiKfs.principalInr).toLocaleString('en-IN')} | EMI: ₹${Number(rbiKfs.monthlyEmiInr).toLocaleString('en-IN')}/mo`,
        `Processing Fee (1%): ₹${Number(rbiKfs.processingFeeInr).toLocaleString('en-IN')} | GST (18%): ₹${Number(rbiKfs.gstOnFeeInr).toLocaleString('en-IN')}`,
        `Net Disbursal (INR): ₹${Number(rbiKfs.netDisbursalInr).toLocaleString('en-IN')}`,
        `Cooling-Off Period: ${rbiKfs.coolingOffDays} days | Nodal Officer: ${rbiKfs.nodalGrievanceOfficer}`,
      ] : []),
    ];
    const blob = new Blob([lines.join('\n')], { type: 'text/plain;charset=utf-8;' });
    const url = URL.createObjectURL(blob);
    const a = document.createElement('a');
    a.href = url;
    a.download = `intellicredit-kfs-loan-${selectedLoan.id}.txt`;
    a.click();
    URL.revokeObjectURL(url);
  };

  const handleAskPolicy = async (e) => {
    e.preventDefault();
    setError('');
    setBusyPolicy(true);
    try {
      const ans = await api.askPolicy(policyQuestion, auth.token);
      setPolicyAnswer(ans);
    } catch (err) {
      setError(err.message);
    } finally {
      setBusyPolicy(false);
    }
  };

  const handleAssignOfficer = async (loanId, officerId) => {
    setError('');
    setNotice('');
    try {
      await api.assignOfficer(loanId, officerId, auth.token);
      setNotice(`Officer assigned to Loan #${loanId}.`);
      await loadLoans();
    } catch (err) {
      setError(err.message);
    }
  };

  const handleAddPolicy = async (e) => {
    e.preventDefault();
    setError('');
    setNotice('');
    try {
      const saved = await api.addPolicy(newPolicy, auth.token);
      setNewPolicy({ title: '', sourceReference: '', content: '' });
      setNotice(`Policy [${saved.sourceReference}] added to the Policy Vault.`);
    } catch (err) {
      setError(err.message);
    }
  };

  const handleDocumentUpload = (e) => {
    const file = e.target.files?.[0];
    if (!file) return;
    const reader = new FileReader();
    reader.onload = () => {
      const text = String(reader.result || '').slice(0, 5000);
      setForm((prev) => ({ ...prev, documentText: text }));
      setNotice(`Loaded "${file.name}" into supporting document text.`);
    };
    reader.readAsText(file);
  };

  const handleCreateStaff = async (e) => {
    e.preventDefault();
    setError('');
    setNotice('');
    try {
      const created = await api.createStaffUser(staffForm, auth.token);
      setStaffForm({ fullName: '', email: '', password: '', role: 'LOAN_OFFICER' });
      setNotice(`Provisioned ${created.role} account for ${created.email}.`);
      await loadLoans();
    } catch (err) {
      setError(err.message);
    }
  };

  if (!auth) {
    return (
      <>
        <header className="topbar">
          <div className="brand">
            <div className="brand-mark">IC</div>
            <div>
              <h1>IntelliCredit</h1>
              <span className="topbar-sub">Credit Appraisal &amp; Underwriting Desk</span>
            </div>
          </div>
          <nav className="nav-links" aria-label="Landing sections">
            <a href="#features">Features</a>
            <a href="#how-it-works">How it works</a>
            <a href="#catalogue">Applicant Guide</a>
            <a href="#roles">Roles</a>
            <a href="#faq">FAQ</a>
            <a href="#contact">Contact</a>
          </nav>
          <div className="user-pill">
            <button
              type="button"
              className="ghost small"
              onClick={() => { setPortalType('applicant'); setAuthMode('login'); setError(''); setAuthInfo(''); setAuthModalOpen(true); }}
            >
              Sign In
            </button>
            <button
              type="button"
              className="gold small"
              onClick={() => { setPortalType('applicant'); setAuthMode('register'); setError(''); setAuthInfo(''); setOtpSent(false); setAuthModalOpen(true); }}
            >
              Create Account
            </button>
            <button
              type="button"
              className="secondary small"
              onClick={() => { setPortalType('staff'); setAuthMode('login'); setError(''); setAuthInfo(''); setOtpSent(false); setAuthModalOpen(true); }}
            >
              Staff Portal
            </button>
            <button type="button" className="ghost small" onClick={toggleTheme}>
              {theme === 'dark' ? '☀ Light' : '☾ Dark'}
            </button>
          </div>
        </header>
        <main className="welcome-shell">
          <section className="welcome-hero">
            <span className="welcome-badge">
              <span className="live-dot" />
              Human-in-the-Loop Credit Appraisal &amp; RBI KFS Desk
            </span>
            <h2 className="welcome-title">crafted for the<br />creditworthy.</h2>
            <p className="welcome-sub">
              Standardize financial spreading, verify GST-Bank-ITR consistency, compute DSCR &amp; Basel III risk, and draft
              auditable credit memos in seconds—while human Loan Officers and Underwriters retain final sign-off.
            </p>
            <div className="btn-row" style={{ marginTop: 0 }}>
              <button
                type="button"
                className="gold"
                onClick={() => { setPortalType('applicant'); setAuthMode('login'); setError(''); setAuthInfo(''); setAuthModalOpen(true); }}
              >
                Applicant Sign In
              </button>
              <button
                type="button"
                className="secondary"
                onClick={() => { setPortalType('applicant'); setAuthMode('register'); setError(''); setAuthInfo(''); setOtpSent(false); setAuthModalOpen(true); }}
              >
                Create Applicant Account
              </button>
              <a href="#catalogue" className="ghost" style={{ display: 'inline-flex', alignItems: 'center', padding: '0.62rem 1.05rem', borderRadius: '9px', border: '1px solid var(--border)', textDecoration: 'none', fontWeight: 600, fontSize: '0.88rem', color: 'var(--text)' }}>
                Applicant Guide &amp; Catalogue
              </a>
            </div>
            <div className="welcome-stats">
              <div className="welcome-stat">
                <div className="welcome-stat-val">0.796 AUC</div>
                <div className="welcome-stat-lbl">Calibrated ML Scoring (2,500-Loan Set)</div>
              </div>
              <div className="welcome-stat">
                <div className="welcome-stat-val">GST • Bank • ITR</div>
                <div className="welcome-stat-lbl">Cross-Statement Reconciliation</div>
              </div>
              <div className="welcome-stat">
                <div className="welcome-stat-val">RBI KFS</div>
                <div className="welcome-stat-lbl">FOIR, PSL &amp; 3-Day Cooling-Off</div>
              </div>
              <div className="welcome-stat">
                <div className="welcome-stat-val">4 Roles</div>
                <div className="welcome-stat-lbl">Maker-Checker Governance</div>
              </div>
            </div>
          </section>

          <section className="hero-visual-wrap">
            <img
              src="/images/hero-fintech-desk.jpg"
              alt="Intelligent Loan Approval & Real-Time Credit Desk Illustration"
              className="hero-visual-img"
            />
            <div className="hero-visual-caption">
              <span><span className="live-dot" />Spreading, Ratios &amp; Human-Reviewed Credit Memo</span>
              <span style={{ color: 'var(--gold)', fontWeight: 600 }}>100% Auditable</span>
            </div>
          </section>
        </main>

        <section id="how-it-works" className="landing-section">
          <h3 className="section-heading">From Application to Committee-Ready Credit Memo in 4 Steps</h3>
          <p className="section-sub">Solving slow manual spreading, GST/bank mismatch blind spots, inconsistent memos, and opaque rejections.</p>
          <div className="grid-4">
            <div className="info-tile">
              <h4>1. Upload &amp; Extract</h4>
              <p>Applicants submit facility details, financial statements, PAN/Aadhaar, and bureau scores with idempotency protection.</p>
            </div>
            <div className="info-tile">
              <h4>2. Spread &amp; Reconcile</h4>
              <p>Loan Officers spread EBITDA, debt service, DSCR, ICR, TOL/TNW, and cross-check GST vs Bank Credits vs ITR.</p>
            </div>
            <div className="info-tile">
              <h4>3. Score &amp; Stress Test</h4>
              <p>Explainable ML PD drivers, 3 macro stress scenarios, Basel III VaR, and 3 Counter-Offer options run automatically.</p>
            </div>
            <div className="info-tile">
              <h4>4. Human Review &amp; KFS</h4>
              <p>Loan Officers edit the Credit Memo &amp; covenants; Underwriters sign off final sanction with downloadable INR RBI KFS.</p>
            </div>
          </div>
          {!isStaff && loans.some((l) => l.status === 'DOCUMENT_VERIFICATION' || l.status === 'APPROVED') && (
            <div style={{ marginTop: '0.75rem', paddingTop: '0.65rem', borderTop: '1px solid var(--border)', display: 'flex', gap: '0.5rem', flexWrap: 'wrap', alignItems: 'center' }}>
              <strong style={{ fontSize: '0.8rem', color: 'var(--gold)' }}>Action Inbox:</strong>
              {loans
                .filter((l) => l.status === 'DOCUMENT_VERIFICATION' || l.status === 'APPROVED')
                .slice(0, 3)
                .map((l) => (
                  <button
                    key={l.id}
                    type="button"
                    className="ghost small"
                    onClick={() => { setActiveTab('loans'); handleInspect(l); }}
                  >
                    #{l.id} {l.status === 'DOCUMENT_VERIFICATION' ? 'Upload Requested Docs →' : 'Sanction Ready / e-Sign →'}
                  </button>
                ))}
            </div>
          )}
        </section>

        <section id="features" className="feedback-section">
          <div className="welcome-pillars">
            <div className="welcome-pillar">
              <img src="/images/cartoon-instant-loan.jpg" alt="Instant Origination" className="pillar-img" />
              <div className="welcome-pillar-title">Cash Flow &amp; Spreading</div>
              <div className="welcome-pillar-desc">
                Instant DSCR, ICR, TOL/TNW, EMI stress testing, and Prepayment Foreclosure savings before sanction.
              </div>
            </div>
            <div className="welcome-pillar">
              <img src="/images/cartoon-risk-engine.jpg" alt="Smart Counter-Offer Engine" className="pillar-img" />
              <div className="welcome-pillar-title">Fraud, ML &amp; Counter-Offers</div>
              <div className="welcome-pillar-desc">
                Detects GST vs bank mismatches, flags anomalies, explains score drivers, and structures 3 Counter-Offers.
              </div>
            </div>
            <div className="welcome-pillar">
              <img src="/images/cartoon-rbi-trust.jpg" alt="Regulatory Trust & KFS" className="pillar-img" />
              <div className="welcome-pillar-title">RBI KFS &amp; Security Perfection</div>
              <div className="welcome-pillar-desc">
                Tracks collateral haircuts, LTV, CERSAI/ROC charge status, SMA early warnings, and full RBI KFS disclosures.
              </div>
            </div>
          </div>
          {!isStaff && loans.some((l) => l.status === 'DOCUMENT_VERIFICATION' || l.status === 'APPROVED') && (
            <div style={{ marginTop: '0.75rem', paddingTop: '0.65rem', borderTop: '1px solid var(--border)', display: 'flex', gap: '0.5rem', flexWrap: 'wrap', alignItems: 'center' }}>
              <strong style={{ fontSize: '0.8rem', color: 'var(--gold)' }}>Action Inbox:</strong>
              {loans
                .filter((l) => l.status === 'DOCUMENT_VERIFICATION' || l.status === 'APPROVED')
                .slice(0, 3)
                .map((l) => (
                  <button
                    key={l.id}
                    type="button"
                    className="ghost small"
                    onClick={() => { setActiveTab('loans'); handleInspect(l); }}
                  >
                    #{l.id} {l.status === 'DOCUMENT_VERIFICATION' ? 'Upload Requested Docs →' : 'Sanction Ready / e-Sign →'}
                  </button>
                ))}
            </div>
          )}
        </section>

        <section id="catalogue" className="landing-section">
          <div className="card">
            <div className="card-header">
              <div>
                <h3 style={{ margin: 0 }}>Applicant Catalogue — How to Use, Do&apos;s &amp; Don&apos;ts &amp; Worked Example</h3>
                <p style={{ margin: '0.25rem 0 0', fontSize: '0.84rem', color: 'var(--muted)' }}>
                  Everything an Applicant needs before applying — what it solves, step-by-step instructions, and a worked example. (Staff guides are available inside the Loan Officer &amp; Underwriter portals.)
                </p>
              </div>
              <span className="role-chip">Applicant Guide</span>
            </div>
            {(() => {
              const item = ROLE_CATALOGUE.APPLICANT;
              return (
                <div style={{ display: 'grid', gap: '0.85rem' }}>
                  <div className="preview-bar" style={{ marginTop: 0 }}>
                    <strong>What {item.label} Solves:</strong> {item.solves}
                  </div>
                  <div className="grid-2">
                    <div className="ai-box" style={{ marginTop: 0 }}>
                      <strong>How to Use ({item.label})</strong>
                      <div style={{ marginTop: '0.45rem', display: 'grid', gap: '0.35rem', fontSize: '0.82rem', color: 'var(--muted)' }}>
                        {item.howToUse.map((step) => <div key={step}>{step}</div>)}
                      </div>
                    </div>
                    <div className="ai-box" style={{ marginTop: 0 }}>
                      <strong>Do&apos;s &amp; Don&apos;ts</strong>
                      <div style={{ marginTop: '0.45rem', display: 'grid', gap: '0.3rem', fontSize: '0.81rem' }}>
                        {item.dos.map((d) => <div key={d} style={{ color: 'var(--emerald)' }}>✓ DO: {d}</div>)}
                        {item.donts.map((d) => <div key={d} style={{ color: '#f87171' }}>✕ DON&apos;T: {d}</div>)}
                      </div>
                    </div>
                  </div>
                  <div className="ai-box" style={{ marginTop: 0, display: 'flex', justifyContent: 'space-between', alignItems: 'center', flexWrap: 'wrap', gap: '0.75rem' }}>
                    <div style={{ fontSize: '0.82rem', flex: 1, minWidth: '240px' }}>
                      <strong>Worked Example:</strong> {item.example}
                    </div>
                    <button
                      type="button"
                      className="gold small"
                      onClick={() => {
                        setPortalType('applicant');
                        setAuthMode('login');
                        setError('');
                        setAuthInfo('');
                        setAuthModalOpen(true);
                      }}
                    >
                      {item.ctaLabel} →
                    </button>
                  </div>
                </div>
              );
            })()}
          </div>
        </section>

        <section id="roles" className="landing-section">
          <h3 className="section-heading">Maker-Checker Role Responsibilities</h3>
          <p className="section-sub">Strict separation of duties—no single user can originate, appraise, and self-approve a facility.</p>
          <div className="grid-4">
            <div className="info-tile">
              <h4>Applicant</h4>
              <p>• Simulate EMI, ML Credit Coach &amp; Foreclosure savings<br />• Scan statements &amp; verify PAN/Aadhaar KYC<br />• Submit applications &amp; view RBI KFS</p>
            </div>
            <div className="info-tile">
              <h4>Loan Officer</h4>
              <p>• Collect KYC &amp; assign cases<br />• Run DSCR/ICR spreading, GST-Bank-ITR reconciliation, Collateral Haircut &amp; CERSAI checks<br />• Draft Credit Memo &amp; flag SMA early warnings</p>
            </div>
            <div className="info-tile">
              <h4>Underwriter</h4>
              <p>• Review Basel III ECL, 99% VaR &amp; RAROC<br />• Validate policy compliance &amp; deviations<br />• Final Sanction, Decline &amp; STP Sign-Off</p>
            </div>
            <div className="info-tile">
              <h4>Sole Admin</h4>
              <p>• Approve or decline Officer &amp; Underwriter signups<br />• Remove inactive/bad profiles &amp; handle reactivation emails<br />• Monitor JVM telemetry &amp; system health</p>
            </div>
          </div>
          {!isStaff && loans.some((l) => l.status === 'DOCUMENT_VERIFICATION' || l.status === 'APPROVED') && (
            <div style={{ marginTop: '0.75rem', paddingTop: '0.65rem', borderTop: '1px solid var(--border)', display: 'flex', gap: '0.5rem', flexWrap: 'wrap', alignItems: 'center' }}>
              <strong style={{ fontSize: '0.8rem', color: 'var(--gold)' }}>Action Inbox:</strong>
              {loans
                .filter((l) => l.status === 'DOCUMENT_VERIFICATION' || l.status === 'APPROVED')
                .slice(0, 3)
                .map((l) => (
                  <button
                    key={l.id}
                    type="button"
                    className="ghost small"
                    onClick={() => { setActiveTab('loans'); handleInspect(l); }}
                  >
                    #{l.id} {l.status === 'DOCUMENT_VERIFICATION' ? 'Upload Requested Docs →' : 'Sanction Ready / e-Sign →'}
                  </button>
                ))}
            </div>
          )}
        </section>

        <section className="landing-section">
          <div className="compare-card">
            <strong style={{ fontSize: '0.95rem' }}>Human-in-the-Loop &amp; Supported Data Sources</strong>
            <div className="compare-grid">
              <div className="compare-col">
                <div style={{ fontWeight: 700, marginBottom: '0.3rem', color: 'var(--gold)' }}>Supported Data &amp; Integrations</div>
                <div>• GST Returns (GSTR-3B / turnover reconciliation)</div>
                <div>• Bank Statements (credits, cashflow &amp; anomaly scan)</div>
                <div>• ITR &amp; Audited Financials (EBITDA, TOL/TNW, DSCR)</div>
                <div>• Credit Bureau (CIBIL/FICO) &amp; Live Market FX/Repo</div>
              </div>
              <div className="compare-col highlight">
                <div style={{ fontWeight: 700, marginBottom: '0.3rem', color: 'var(--gold)' }}>Governance &amp; Privacy Guarantee</div>
                <div>• AI assists with extraction, ratios &amp; memo drafting—never approves blindly</div>
                <div>• Every score displays exact log-odds risk drivers</div>
                <div>• Immutable compliance audit ledger &amp; 256-bit JWT revocation</div>
                <div>• Built for Banks, NBFCs, MSME Lenders &amp; Credit Analysts</div>
              </div>
            </div>
          </div>
          {!isStaff && loans.some((l) => l.status === 'DOCUMENT_VERIFICATION' || l.status === 'APPROVED') && (
            <div style={{ marginTop: '0.75rem', paddingTop: '0.65rem', borderTop: '1px solid var(--border)', display: 'flex', gap: '0.5rem', flexWrap: 'wrap', alignItems: 'center' }}>
              <strong style={{ fontSize: '0.8rem', color: 'var(--gold)' }}>Action Inbox:</strong>
              {loans
                .filter((l) => l.status === 'DOCUMENT_VERIFICATION' || l.status === 'APPROVED')
                .slice(0, 3)
                .map((l) => (
                  <button
                    key={l.id}
                    type="button"
                    className="ghost small"
                    onClick={() => { setActiveTab('loans'); handleInspect(l); }}
                  >
                    #{l.id} {l.status === 'DOCUMENT_VERIFICATION' ? 'Upload Requested Docs →' : 'Sanction Ready / e-Sign →'}
                  </button>
                ))}
            </div>
          )}
        </section>

        <section id="faq" className="landing-section">
          <h3 className="section-heading">Frequently Asked Questions</h3>
          <div className="grid-2">
            <div className="faq-item">
              <strong>Does AI approve or reject loans automatically without human review?</strong>
              <p>No. AI structures financial ratios, reconciles GST/bank figures, and drafts the Credit Memo, while human Loan Officers and Underwriters hold final sanction authority.</p>
            </div>
            <div className="faq-item">
              <strong>How are Loan Officers &amp; Underwriters onboarded securely?</strong>
              <p>Staff members register through the separate Staff Portal with Email OTP verification and remain locked until the Sole Administrator approves their account.</p>
            </div>
          </div>
          {!isStaff && loans.some((l) => l.status === 'DOCUMENT_VERIFICATION' || l.status === 'APPROVED') && (
            <div style={{ marginTop: '0.75rem', paddingTop: '0.65rem', borderTop: '1px solid var(--border)', display: 'flex', gap: '0.5rem', flexWrap: 'wrap', alignItems: 'center' }}>
              <strong style={{ fontSize: '0.8rem', color: 'var(--gold)' }}>Action Inbox:</strong>
              {loans
                .filter((l) => l.status === 'DOCUMENT_VERIFICATION' || l.status === 'APPROVED')
                .slice(0, 3)
                .map((l) => (
                  <button
                    key={l.id}
                    type="button"
                    className="ghost small"
                    onClick={() => { setActiveTab('loans'); handleInspect(l); }}
                  >
                    #{l.id} {l.status === 'DOCUMENT_VERIFICATION' ? 'Upload Requested Docs →' : 'Sanction Ready / e-Sign →'}
                  </button>
                ))}
            </div>
          )}
        </section>

        {authModalOpen && (
          <div className="auth-modal-backdrop" onClick={() => setAuthModalOpen(false)}>
            <div className={`card auth-modal-card ${authMode === 'register' ? 'wide' : ''}`} onClick={(e) => e.stopPropagation()}>
              <div className="card-header" style={{ marginBottom: '0.5rem' }}>
                <h3 style={{ margin: 0, fontSize: '1.2rem' }}>
                  {portalType === 'admin'
                    ? 'Sole Admin Console'
                    : portalType === 'staff'
                      ? (authMode === 'login' ? 'Officer & Underwriter Sign In' : authMode === 'register' ? 'Request Staff Account' : 'Reset Staff Password')
                      : (authMode === 'login' ? 'Applicant Sign In' : authMode === 'register' ? 'Create Applicant Account' : 'Reset Password via Email OTP')}
                </h3>
                <button type="button" className="ghost small" onClick={() => setAuthModalOpen(false)}>✕ Close</button>
              </div>
              <p className="hero-sub" style={{ marginBottom: '1rem' }}>
                {portalType === 'admin'
                  ? 'Restricted to the Sole Administrator account.'
                  : portalType === 'staff'
                    ? 'Loan Officers & Underwriters: new staff accounts require Sole Admin approval before login.'
                    : authMode === 'forgot'
                      ? 'Enter your registered email to receive a 6-digit security OTP.'
                      : 'Sign in or create an Applicant profile with 6-digit email OTP verification.'}
              </p>
            {portalType !== 'admin' && (
            <div className="btn-row" style={{ marginTop: 0, marginBottom: '1rem' }}>
              <button
                type="button"
                className={authMode === 'login' ? '' : 'ghost'}
                style={{ flex: 1 }}
                onClick={() => { setAuthMode('login'); setError(''); setAuthInfo(''); setOtpSent(false); }}
              >
                Sign In
              </button>
              <button
                type="button"
                className={authMode === 'register' ? '' : 'ghost'}
                style={{ flex: 1 }}
                onClick={() => { setAuthMode('register'); setError(''); setAuthInfo(''); setOtpSent(false); }}
              >
                {portalType === 'staff' ? 'Request Staff Access' : 'Create Account'}
              </button>
            </div>
            )}

            {error && <div className="alert error" style={{ marginBottom: '0.75rem' }}>{error}</div>}
            {authInfo && <div className="alert success" style={{ marginBottom: '0.75rem' }}>{authInfo}</div>}

            <form onSubmit={handleAuthSubmit} noValidate>
              {authMode === 'register' ? (
                <>
                  <div className="form-row-2">
                    <div>
                      <label>Full Name</label>
                      <input
                        className={authErrors.fullName ? 'input-invalid' : ''}
                        value={fullName}
                        onChange={(e) => setFullName(e.target.value)}
                        placeholder="Alex Rivera"
                      />
                      {authErrors.fullName && <div className="field-error">{authErrors.fullName}</div>}
                    </div>
                    <div>
                      <label>Work or Personal Email</label>
                      <input
                        type="email"
                        className={email && authErrors.email ? 'input-invalid' : ''}
                        value={email}
                        onChange={(e) => setEmail(e.target.value)}
                        placeholder="name@company.com"
                      />
                      {email && authErrors.email && <div className="field-error">{authErrors.email}</div>}
                    </div>
                  </div>

                  <div className="form-row-2" style={{ marginTop: '0.25rem' }}>
                    <div>
                      <label>Phone Number</label>
                      <input
                        value={phoneNumber}
                        onChange={(e) => setPhoneNumber(e.target.value)}
                        placeholder="+91 98765 43210"
                      />
                    </div>
                    <div>
                      <label>City</label>
                      <input
                        value={city}
                        onChange={(e) => setCity(e.target.value)}
                        placeholder="Bengaluru"
                      />
                    </div>
                  </div>

                  {portalType === 'staff' ? (
                    <div className="form-row-2" style={{ marginTop: '0.25rem' }}>
                      <div>
                        <label>Staff Role</label>
                        <select value={staffRole} onChange={(e) => setStaffRole(e.target.value)}>
                          <option value="LOAN_OFFICER">LOAN_OFFICER</option>
                          <option value="UNDERWRITER">UNDERWRITER</option>
                        </select>
                      </div>
                      <div>
                        <label>Employee ID</label>
                        <input
                          value={employeeId}
                          onChange={(e) => setEmployeeId(e.target.value.toUpperCase())}
                          placeholder="EMP-LO-105"
                        />
                      </div>
                    </div>
                  ) : (
                    <div className="form-row-2" style={{ marginTop: '0.25rem' }}>
                      <div>
                        <label>Employment Type</label>
                        <select value={employmentType} onChange={(e) => setEmploymentType(e.target.value)}>
                          <option value="Salaried">Salaried</option>
                          <option value="Self-Employed">Self-Employed</option>
                          <option value="Business Owner">Business Owner</option>
                        </select>
                      </div>
                      <div>
                        <label>PAN Number (Optional)</label>
                        <input
                          value={panNumber}
                          onChange={(e) => setPanNumber(e.target.value.toUpperCase())}
                          placeholder="ABCDE1234F"
                          maxLength={10}
                        />
                      </div>
                    </div>
                  )}

                  <div className="form-row-2" style={{ marginTop: '0.25rem' }}>
                    <div>
                      <label>Password</label>
                      <div className="otp-inline-row">
                        <input
                          type={showPassword ? 'text' : 'password'}
                          className={password && authErrors.password ? 'input-invalid' : ''}
                          value={password}
                          onChange={(e) => setPassword(e.target.value)}
                          placeholder="8+ chars (A-z, 0-9, !@#)"
                        />
                        <button type="button" className="ghost small" onClick={() => setShowPassword((s) => !s)}>
                          {showPassword ? 'Hide' : 'Show'}
                        </button>
                      </div>
                      {password && authErrors.password && <div className="field-error">{authErrors.password}</div>}
                    </div>
                    <div>
                      <label>6-Digit Email OTP</label>
                      <div className="otp-inline-row">
                        <input
                          value={otp}
                          onChange={(e) => setOtp(e.target.value)}
                          placeholder="6-digit code"
                          maxLength={6}
                        />
                        <button type="button" className="secondary small" onClick={handleSendOtp} disabled={busy}>
                          {otpSent ? 'Resend' : 'Send OTP'}
                        </button>
                      </div>
                      {otpSent && authErrors.otp && <div className="field-error">{authErrors.otp}</div>}
                    </div>
                  </div>
                </>
              ) : (
                <>
                  <label>Work or Personal Email</label>
                  <input
                    type="email"
                    className={email && authErrors.email ? 'input-invalid' : ''}
                    value={email}
                    onChange={(e) => setEmail(e.target.value)}
                    placeholder="name@company.com"
                  />
                  {email && authErrors.email && <div className="field-error">{authErrors.email}</div>}

                  <label>{authMode === 'forgot' ? 'New Password' : 'Password'}</label>
                  <div className="otp-inline-row">
                    <input
                      type={showPassword ? 'text' : 'password'}
                      className={password && authErrors.password ? 'input-invalid' : ''}
                      value={password}
                      onChange={(e) => setPassword(e.target.value)}
                      placeholder={authMode === 'forgot' ? '8+ chars (A-z, 0-9, !@#)' : 'Enter your password'}
                    />
                    <button type="button" className="ghost small" onClick={() => setShowPassword((s) => !s)}>
                      {showPassword ? 'Hide' : 'Show'}
                    </button>
                  </div>
                  {password && authErrors.password && <div className="field-error">{authErrors.password}</div>}

                  {authMode === 'forgot' && (
                    <div style={{ marginTop: '0.5rem' }}>
                      <label>6-Digit Email OTP</label>
                      <div className="otp-inline-row">
                        <input
                          value={otp}
                          onChange={(e) => setOtp(e.target.value)}
                          placeholder="Enter 6-digit OTP from email"
                          maxLength={6}
                        />
                        <button type="button" className="secondary small" onClick={handleSendOtp} disabled={busy}>
                          {otpSent ? 'Resend' : 'Send OTP'}
                        </button>
                      </div>
                      {otpSent && authErrors.otp && <div className="field-error">{authErrors.otp}</div>}
                    </div>
                  )}
                </>
              )}

              <div className="btn-row">
                <button type="submit" className="gold" style={{ width: '100%' }} disabled={busy || Object.keys(authErrors).length > 0}>
                  {busy
                    ? 'Processing...'
                    : authMode === 'login'
                      ? 'Enter Desk'
                      : authMode === 'register'
                        ? (otpSent ? 'Verify OTP & Open Profile' : 'Send Verification OTP')
                        : (otpSent ? 'Verify OTP & Reset Password' : 'Send Reset OTP')}
                </button>
              </div>

              {error && error.toLowerCase().includes('removed by the administrator') && (
                <div className="ai-box" style={{ marginTop: '0.75rem' }}>
                  <div style={{ fontSize: '0.82rem', marginBottom: '0.45rem' }}>
                    <strong>Request Account Reactivation</strong> — sends an email directly to the Administrator (<code>intellicreditai.support@gmail.com</code>).
                  </div>
                  <input
                    placeholder="Optional reason for reactivation..."
                    value={reactivateReason}
                    onChange={(e) => setReactivateReason(e.target.value)}
                  />
                  <div className="btn-row">
                    <button
                      type="button"
                      className="secondary small"
                      disabled={busy}
                      onClick={async () => {
                        setBusy(true);
                        setError('');
                        try {
                          const res = await api.requestReactivation(email.trim(), reactivateReason);
                          setAuthInfo(res.message);
                          setReactivateReason('');
                        } catch (err) {
                          setError(err.message);
                        } finally {
                          setBusy(false);
                        }
                      }}
                    >
                      Send Reactivation Email to Admin
                    </button>
                  </div>
                </div>
              )}

              {authMode === 'login' && (
                <div style={{ textAlign: 'right', marginTop: '0.55rem' }}>
                  <button
                    type="button"
                    className="ghost small"
                    onClick={() => { setAuthMode('forgot'); setError(''); setAuthInfo(''); setOtpSent(false); setOtp(''); }}
                  >
                    Forgot Password?
                  </button>
                </div>
              )}
              {authMode === 'forgot' && (
                <div style={{ textAlign: 'right', marginTop: '0.55rem' }}>
                  <button
                    type="button"
                    className="ghost small"
                    onClick={() => { setAuthMode('login'); setError(''); setAuthInfo(''); setOtpSent(false); }}
                  >
                    Back to Sign In
                  </button>
                </div>
              )}
            </form>

            <div style={{ marginTop: '0.85rem', paddingTop: '0.7rem', borderTop: '1px solid var(--border)', fontSize: '0.74rem', color: 'var(--muted)', textAlign: 'center' }}>
              Protected by 256-bit JWT, Redis session revocation, 5-attempt lockout &amp; Gmail OTP verification.
            </div>
            </div>
          </div>
        )}
        <section className="feedback-section">
          <div className="grid-2">
            <div className="card">
              <h3 style={{ marginTop: 0, marginBottom: '0.35rem' }}>Platform Feedback</h3>
              <p style={{ marginTop: 0, fontSize: '0.84rem', color: 'var(--muted)' }}>
                Share your review as a reviewer, teammate, recruiter, or borrower — saved live in real time.
              </p>
              {fbNotice && <div className="preview-bar" style={{ marginBottom: '0.75rem' }}>{fbNotice}</div>}
              <form onSubmit={handleFeedbackSubmit}>
                <div className="form-row-2">
                  <div>
                    <label>Your Name</label>
                    <input
                      value={fbForm.authorName}
                      onChange={(e) => setFbForm({ ...fbForm, authorName: e.target.value })}
                      placeholder="Alex / Teammate"
                      required
                      minLength={2}
                    />
                  </div>
                  <div>
                    <label>Role</label>
                    <select value={fbForm.authorRole} onChange={(e) => setFbForm({ ...fbForm, authorRole: e.target.value })}>
                      <option value="Reviewer">Reviewer</option>
                      <option value="Teammate">Teammate</option>
                      <option value="Recruiter">Recruiter</option>
                      <option value="Underwriter">Underwriter</option>
                      <option value="Applicant">Applicant</option>
                    </select>
                  </div>
                </div>
                <label>Rating</label>
                <div style={{ display: 'flex', gap: '0.4rem', marginBottom: '0.5rem' }}>
                  {[1, 2, 3, 4, 5].map((star) => (
                    <button
                      key={star}
                      type="button"
                      className={`star-btn ${fbForm.rating >= star ? 'active' : ''}`}
                      onClick={() => setFbForm({ ...fbForm, rating: star })}
                    >
                      ★ {star}
                    </button>
                  ))}
                </div>
                <label>Feedback</label>
                <textarea
                  rows="3"
                  value={fbForm.comment}
                  onChange={(e) => setFbForm({ ...fbForm, comment: e.target.value })}
                  placeholder="Share what worked well or what we should improve..."
                  required
                  minLength={4}
                />
                <div className="btn-row">
                  <button type="submit" className="gold" disabled={fbBusy}>
                    {fbBusy ? 'Submitting...' : 'Submit Feedback'}
                  </button>
                </div>
              </form>
            </div>
            <div className="card">
              <div className="card-header">
                <h3 style={{ margin: 0 }}>Recent Reviews</h3>
                <span className="role-chip">{feedbackList.length} saved</span>
              </div>
              <div className="feedback-list">
                {feedbackList.map((fb) => (
                  <div key={fb.id} className="feedback-item">
                    <div style={{ display: 'flex', justifyContent: 'space-between', alignItems: 'center', marginBottom: '0.25rem' }}>
                      <strong>{fb.authorName} <span style={{ fontWeight: 400, color: 'var(--muted)', fontSize: '0.8rem' }}>• {fb.authorRole}</span></strong>
                      <span style={{ color: 'var(--gold)', fontSize: '0.85rem' }}>{'★'.repeat(fb.rating || 5)}</span>
                    </div>
                    <div style={{ fontSize: '0.85rem', color: 'var(--muted)' }}>{fb.comment}</div>
                  </div>
                ))}
                {feedbackList.length === 0 && (
                  <div style={{ fontSize: '0.85rem', color: 'var(--muted)' }}>
                    No reviews yet — be the first to leave feedback on IntelliCredit AI!
                  </div>
                )}
              </div>
            </div>
          </div>
          {!isStaff && loans.some((l) => l.status === 'DOCUMENT_VERIFICATION' || l.status === 'APPROVED') && (
            <div style={{ marginTop: '0.75rem', paddingTop: '0.65rem', borderTop: '1px solid var(--border)', display: 'flex', gap: '0.5rem', flexWrap: 'wrap', alignItems: 'center' }}>
              <strong style={{ fontSize: '0.8rem', color: 'var(--gold)' }}>Action Inbox:</strong>
              {loans
                .filter((l) => l.status === 'DOCUMENT_VERIFICATION' || l.status === 'APPROVED')
                .slice(0, 3)
                .map((l) => (
                  <button
                    key={l.id}
                    type="button"
                    className="ghost small"
                    onClick={() => { setActiveTab('loans'); handleInspect(l); }}
                  >
                    #{l.id} {l.status === 'DOCUMENT_VERIFICATION' ? 'Upload Requested Docs →' : 'Sanction Ready / e-Sign →'}
                  </button>
                ))}
            </div>
          )}
        </section>

        <footer id="contact" className="founder-footer">
          <div className="founder-card">
            <div>
              <div className="kpi-label" style={{ marginBottom: '0.25rem' }}>About Us &amp; Founder</div>
              <div style={{ fontSize: '1.05rem', fontWeight: 700 }}>Shaik Musheer — Founder, IntelliCredit AI</div>
              <div style={{ fontSize: '0.84rem', color: 'var(--muted)', maxWidth: '62ch', marginTop: '0.25rem' }}>
                Built to make institutional-grade credit evaluation transparent, fair, and instant for borrowers, underwriters, and modern financial teams.
              </div>
            </div>
            <div className="founder-links">
              <a className="founder-link" href="mailto:intellicreditai.support@gmail.com">
                ✉ intellicreditai.support@gmail.com
              </a>
              <a className="founder-link" href="https://www.linkedin.com/in/shaikmusheer" target="_blank" rel="noreferrer">
                LinkedIn
              </a>
              <a className="founder-link" href="https://substack.com/@shaikmusheer" target="_blank" rel="noreferrer">
                Substack
              </a>
              <a className="founder-link" href="https://github.com/musheer000/intellicredit-ai" target="_blank" rel="noreferrer">
                GitHub
              </a>
              <button
                type="button"
                className="founder-link"
                style={{ background: 'transparent', cursor: 'pointer' }}
                onClick={() => { setPortalType('admin'); setAuthMode('login'); setError(''); setAuthInfo(''); setEmail(''); setPassword(''); setAuthModalOpen(true); }}
              >
                Admin Console
              </button>
            </div>
          </div>
        </footer>
      </>
    );
  }

  return (
    <>
      <header className="topbar">
        <div className="brand">
          <div className="brand-mark">IC</div>
          <div>
            <h1>IntelliCredit</h1>
            <span className="topbar-sub">Private Credit &amp; Underwriting Desk</span>
          </div>
        </div>
        <div className="user-pill">
          <button type="button" className="ghost small" onClick={() => setRoleGuideOpen(true)}>
            ? How to Use
          </button>
          <button type="button" className="ghost small" onClick={toggleCurrency} title="Switch display format">
            {currency === 'INR' ? '₹ INR' : '$ USD'}
          </button>
          <button type="button" className="ghost small" onClick={toggleTheme}>
            {theme === 'dark' ? '☀ Light' : '☾ Dark'}
          </button>
          <span style={{ fontSize: '0.88rem', fontWeight: 500 }}>{auth.fullName}</span>
          <span className="role-chip">{auth.role}</span>
          <button type="button" className="ghost small" onClick={() => setPwModalOpen((o) => !o)}>
            Password
          </button>
          <button className="secondary small" onClick={handleSignOut}>
            Sign Out
          </button>
        </div>
      </header>

      <nav className="desk-nav" aria-label="Workspace Pages">
        <button type="button" className={`desk-tab ${activeTab === 'apply' ? 'active' : ''}`} onClick={() => setActiveTab('apply')}>
          Apply &amp; Simulate
        </button>
        <button type="button" className={`desk-tab ${activeTab === 'loans' ? 'active' : ''}`} onClick={() => setActiveTab('loans')}>
          {isStaff ? 'Underwriting Desk' : 'My Applications'} ({loans.length})
        </button>
        <button type="button" className={`desk-tab ${activeTab === 'copilot' ? 'active' : ''}`} onClick={() => setActiveTab('copilot')}>
          Policy Copilot
        </button>
        <button type="button" className={`desk-tab ${activeTab === 'aihub' ? 'active' : ''}`} onClick={() => setActiveTab('aihub')}>
          AI &amp; ML Hub
        </button>
        <button
          type="button"
          className={`desk-tab ${activeTab === 'profile' ? 'active' : ''}`}
          onClick={async () => {
            setActiveTab('profile');
            if (!profileData && auth?.token) {
              try {
                const p = await api.getMyProfile(auth.token);
                setProfileData(p);
                setProfileForm({
                  fullName: p.fullName || '',
                  phoneNumber: p.phoneNumber || '',
                  city: p.city || '',
                  employmentType: p.employmentType || 'Salaried',
                  panNumber: p.panNumber || '',
                });
              } catch { /* ignore */ }
            }
          }}
        >
          Profile &amp; Security
        </button>
        {isStaff && (
          <button type="button" className={`desk-tab ${activeTab === 'analytics' ? 'active' : ''}`} onClick={() => setActiveTab('analytics')}>
            Portfolio &amp; Live Risk
          </button>
        )}
        {isAdmin && (
          <button type="button" className={`desk-tab ${activeTab === 'admin' ? 'active' : ''}`} onClick={() => setActiveTab('admin')}>
            Admin &amp; Telemetry
          </button>
        )}
        <button type="button" className={`desk-tab ${activeTab === 'feedback' ? 'active' : ''}`} onClick={() => setActiveTab('feedback')}>
          Feedback
        </button>
      </nav>

      <main className="container">
        {pwModalOpen && (
          <section className="card">
            <div className="card-header">
              <h2>Change Account Password</h2>
              <button className="ghost small" onClick={() => setPwModalOpen(false)}>Close</button>
            </div>
            <form onSubmit={handleChangePassword}>
              <div className="form-row-2">
                <input
                  type="password"
                  placeholder="Current Password"
                  value={pwForm.currentPassword}
                  onChange={(e) => setPwForm({ ...pwForm, currentPassword: e.target.value })}
                  required
                />
                <input
                  type="password"
                  placeholder="New Password (min 8 chars)"
                  minLength={8}
                  value={pwForm.newPassword}
                  onChange={(e) => setPwForm({ ...pwForm, newPassword: e.target.value })}
                  required
                />
              </div>
              <div className="btn-row">
                <button type="submit" className="gold small">Update Password</button>
              </div>
            </form>
            <div style={{ marginTop: '1.25rem', borderTop: '1px solid var(--border)', paddingTop: '1rem' }}>
              <div style={{ display: 'flex', justifyContent: 'space-between', alignItems: 'center', marginBottom: '0.5rem' }}>
                <h3 style={{ margin: 0, fontSize: '1rem' }}>ML Model Monitoring &amp; Drift Control</h3>
                <button
                  type="button"
                  className="ghost small"
                  onClick={() => api.getModelMonitoring(auth.token).then(setModelMonitoring).catch(() => {})}
                >
                  Load Model Telemetry
                </button>
              </div>
              {modelMonitoring && (
                <div className="kpi-grid">
                  <div className="kpi-card"><div className="kpi-label">Logged Decisions</div><div className="kpi-value">{modelMonitoring.totalDecisionsLogged}</div></div>
                  <div className="kpi-card"><div className="kpi-label">Approval Rate</div><div className="kpi-value">{modelMonitoring.approvalRatePct}%</div></div>
                  <div className="kpi-card"><div className="kpi-label">Avg Predicted PD</div><div className="kpi-value">{modelMonitoring.averagePredictedPdPct}%</div></div>
                  <div className="kpi-card"><div className="kpi-label">Drift Status</div><div className="kpi-value" style={{ fontSize: '0.9rem' }}>{modelMonitoring.driftStatus}</div></div>
                </div>
              )}
            </div>
          </section>
        )}
        {error && (
          <div className="alert error">
            <span>{error}</span>
            <button className="ghost small" onClick={() => setError('')}>Dismiss</button>
          </div>
        )}
        {notice && (
          <div className="alert success">
            <span>{notice}</span>
            <button className="ghost small" onClick={() => setNotice('')}>Dismiss</button>
          </div>
        )}

        <section className="card" style={{ marginBottom: '1rem', padding: '1rem 1.25rem' }}>
          <div style={{ display: 'flex', justifyContent: 'space-between', alignItems: 'center', flexWrap: 'wrap', gap: '0.75rem' }}>
            <div>
              <div style={{ fontSize: '1.05rem', fontWeight: 700 }}>
                Welcome back, {auth.fullName}
              </div>
              <div style={{ fontSize: '0.84rem', color: 'var(--muted)' }}>
                {auth.role === 'APPLICANT' && 'Simulate EMI & Python ML risk, ask the Credit Policy Copilot, or submit a new loan facility.'}
                {auth.role === 'LOAN_OFFICER' && 'Review incoming facilities, assign officers, and generate AI executive underwriting briefs.'}
                {auth.role === 'UNDERWRITER' && 'Inspect dossiers for Basel III VaR, Python ML macro stress tests, RBI KFS, and STP Auto-Underwrite.'}
                {auth.role === 'ADMIN' && 'Monitor live portfolio KPIs, GraphQL Kafka risk events, JVM telemetry, and policy governance.'}
              </div>
            </div>
            <div style={{ display: 'flex', gap: '0.45rem', flexWrap: 'wrap', alignItems: 'center' }}>
              <span className={`fraud-pill ${sseConnected ? 'CLEAR' : 'REVIEW_REQUIRED'}`}>
                {sseConnected ? '● Real-Time Stream Live' : '○ Live Sync Ready'}
              </span>
              {liveRates?.rates?.USD_INR && (
                <span className="role-chip">Live FX: 1 USD = ₹{Number(liveRates.rates.USD_INR).toFixed(2)}</span>
              )}
              <button
                type="button"
                className="ghost small"
                onClick={async () => {
                  try {
                    const r = await api.getMarketRates();
                    setLiveRates(r);
                    setNotice('Real-time market benchmark rates refreshed.');
                  } catch { /* ignore */ }
                }}
              >
                ↻ Market Rates
              </button>
            </div>
          </div>
          {!isStaff && loans.some((l) => l.status === 'DOCUMENT_VERIFICATION' || l.status === 'APPROVED') && (
            <div style={{ marginTop: '0.75rem', paddingTop: '0.65rem', borderTop: '1px solid var(--border)', display: 'flex', gap: '0.5rem', flexWrap: 'wrap', alignItems: 'center' }}>
              <strong style={{ fontSize: '0.8rem', color: 'var(--gold)' }}>Action Inbox:</strong>
              {loans
                .filter((l) => l.status === 'DOCUMENT_VERIFICATION' || l.status === 'APPROVED')
                .slice(0, 3)
                .map((l) => (
                  <button
                    key={l.id}
                    type="button"
                    className="ghost small"
                    onClick={() => { setActiveTab('loans'); handleInspect(l); }}
                  >
                    #{l.id} {l.status === 'DOCUMENT_VERIFICATION' ? 'Upload Requested Docs →' : 'Sanction Ready / e-Sign →'}
                  </button>
                ))}
            </div>
          )}
        </section>

        {activeTab === 'analytics' && isStaff && summary && (
          <section className="kpi-grid">
            <div className="kpi-card">
              <div className="kpi-label">Total Portfolio</div>
              <div className="kpi-value">{summary.totalApplications}</div>
            </div>
            <div className="kpi-card">
              <div className="kpi-label">Sanctioned</div>
              <div className="kpi-value">{summary.approvedCount}</div>
            </div>
            <div className="kpi-card">
              <div className="kpi-label">Under Review</div>
              <div className="kpi-value">{summary.underReviewCount}</div>
            </div>
            <div className="kpi-card">
              <div className="kpi-label">Portfolio Score</div>
              <div className="kpi-value">{summary.averageIntelliScore}/100</div>
            </div>
            <div className="kpi-card">
              <div className="kpi-label">Sanctioned Volume</div>
              <div className="kpi-value">{formatMoney(summary.totalApprovedVolume || 0)}</div>
            </div>
            <div style={{ marginTop: '1.25rem', borderTop: '1px solid var(--border)', paddingTop: '1rem' }}>
              <div style={{ display: 'flex', justifyContent: 'space-between', alignItems: 'center', marginBottom: '0.5rem' }}>
                <h3 style={{ margin: 0, fontSize: '1rem' }}>ML Model Monitoring &amp; Drift Control</h3>
                <button
                  type="button"
                  className="ghost small"
                  onClick={() => api.getModelMonitoring(auth.token).then(setModelMonitoring).catch(() => {})}
                >
                  Load Model Telemetry
                </button>
              </div>
              {modelMonitoring && (
                <div className="kpi-grid">
                  <div className="kpi-card"><div className="kpi-label">Logged Decisions</div><div className="kpi-value">{modelMonitoring.totalDecisionsLogged}</div></div>
                  <div className="kpi-card"><div className="kpi-label">Approval Rate</div><div className="kpi-value">{modelMonitoring.approvalRatePct}%</div></div>
                  <div className="kpi-card"><div className="kpi-label">Avg Predicted PD</div><div className="kpi-value">{modelMonitoring.averagePredictedPdPct}%</div></div>
                  <div className="kpi-card"><div className="kpi-label">Drift Status</div><div className="kpi-value" style={{ fontSize: '0.9rem' }}>{modelMonitoring.driftStatus}</div></div>
                </div>
              )}
            </div>
          </section>
        )}

        {activeTab === 'analytics' && isStaff && analytics && (
          <section className="card">
            <div className="card-header">
              <h2>Portfolio Risk &amp; Compliance Mix</h2>
              <span style={{ fontSize: '0.8rem', color: 'var(--muted)' }}>Live Tier Distribution</span>
            </div>
            <div className="form-row-2">
              <div>
                <div className="kpi-label" style={{ marginBottom: '0.5rem' }}>By Risk Tier</div>
                <div style={{ display: 'flex', gap: '0.5rem', flexWrap: 'wrap' }}>
                  {Object.entries(analytics.byRiskTier || {}).map(([tier, cnt]) => (
                    <span key={tier} className={`grade-pill ${tier}`}>{tier}: {cnt}</span>
                  ))}
                </div>
              </div>
              <div>
                <div className="kpi-label" style={{ marginBottom: '0.5rem' }}>By Risk Shield</div>
                <div style={{ display: 'flex', gap: '0.5rem', flexWrap: 'wrap' }}>
                  {Object.entries(analytics.byFraudVerdict || {}).map(([verdict, cnt]) => (
                    <span key={verdict} className={`fraud-pill ${verdict}`}>{verdict}: {cnt}</span>
                  ))}
                </div>
              </div>
            </div>
            {gqlSnapshot && (
              <div className="preview-bar" style={{ marginTop: '1rem' }}>
                <strong>Risk Intelligence Microservice (GraphQL CQRS):</strong> Events Ingested:{' '}
                <strong>{gqlSnapshot.totalEventsProcessed}</strong> • Loans Tracked:{' '}
                <strong>{gqlSnapshot.uniqueLoansTracked}</strong> • Approved:{' '}
                <strong>{gqlSnapshot.approvedCount}</strong> • Declined:{' '}
                <strong>{gqlSnapshot.rejectedCount}</strong> • Fraud Alerts:{' '}
                <strong>{gqlSnapshot.fraudAlertsDetected}</strong>
              </div>
            )}
            <div style={{ marginTop: '1.25rem', borderTop: '1px solid var(--border)', paddingTop: '1rem' }}>
              <div style={{ display: 'flex', justifyContent: 'space-between', alignItems: 'center', marginBottom: '0.5rem' }}>
                <h3 style={{ margin: 0, fontSize: '1rem' }}>ML Model Monitoring &amp; Drift Control</h3>
                <button
                  type="button"
                  className="ghost small"
                  onClick={() => api.getModelMonitoring(auth.token).then(setModelMonitoring).catch(() => {})}
                >
                  Load Model Telemetry
                </button>
              </div>
              {modelMonitoring && (
                <div className="kpi-grid">
                  <div className="kpi-card"><div className="kpi-label">Logged Decisions</div><div className="kpi-value">{modelMonitoring.totalDecisionsLogged}</div></div>
                  <div className="kpi-card"><div className="kpi-label">Approval Rate</div><div className="kpi-value">{modelMonitoring.approvalRatePct}%</div></div>
                  <div className="kpi-card"><div className="kpi-label">Avg Predicted PD</div><div className="kpi-value">{modelMonitoring.averagePredictedPdPct}%</div></div>
                  <div className="kpi-card"><div className="kpi-label">Drift Status</div><div className="kpi-value" style={{ fontSize: '0.9rem' }}>{modelMonitoring.driftStatus}</div></div>
                </div>
              )}
            </div>
          </section>
        )}

        {(activeTab === 'apply' || activeTab === 'copilot') && (
        <div className="grid-2" style={{ gridTemplateColumns: '1fr' }}>
          {activeTab === 'apply' && (
          <section className="card">
            <div className="card-header">
              <h2 style={{ margin: 0 }}>Credit Application</h2>
              <div style={{ display: 'flex', gap: '0.35rem', flexWrap: 'wrap' }}>
                {[
                  { label: 'Working Capital', purpose: 'Working Capital & Inventory Expansion', amt: '45000', term: '36', inc: '125000', score: '755' },
                  { label: 'Equipment / CNC', purpose: 'SME Equipment & CNC Upgrade', amt: '65000', term: '48', inc: '150000', score: '765' },
                  { label: 'Home / Mortgage', purpose: 'Residential Home Mortgage', amt: '180000', term: '240', inc: '140000', score: '780' },
                  { label: 'Personal', purpose: 'Personal Consolidation Loan', amt: '15000', term: '24', inc: '72000', score: '720' },
                ].map((preset) => (
                  <button
                    key={preset.label}
                    type="button"
                    className="ghost small"
                    onClick={() => {
                      setForm((f) => ({
                        ...f,
                        loanPurpose: preset.purpose,
                        requestedAmount: preset.amt,
                        termMonths: preset.term,
                        annualIncome: preset.inc,
                        creditScore: preset.score,
                      }));
                      setNotice(`Loaded "${preset.label}" template — customize any field before submitting.`);
                    }}
                  >
                    + {preset.label}
                  </button>
                ))}
              </div>
            </div>
            <div style={{ fontSize: '0.82rem', color: 'var(--muted)', marginBottom: '0.75rem' }}>
              How it works: <strong>1. Apply &amp; AI Pre-Scan</strong> → <strong>2. Loan Officer Spreading &amp; Doc Check</strong> → <strong>3. Independent Underwriter Sanction</strong> → <strong>4. Download RBI KFS</strong>.
            </div>
            <form onSubmit={handleCreateLoan} noValidate>
              <label>Loan Purpose</label>
              <input
                className={loanValidation.errs.loanPurpose ? 'input-invalid' : ''}
                value={form.loanPurpose}
                onChange={(e) => setForm({ ...form, loanPurpose: e.target.value })}
              />
              {loanValidation.errs.loanPurpose && <div className="field-error">{loanValidation.errs.loanPurpose}</div>}

              <div className="form-row-2">
                <div>
                  <label>Amount ($1,000 – $5M • {formatMoney(form.requestedAmount)})</label>
                  <input
                    type="number"
                    className={loanValidation.errs.requestedAmount ? 'input-invalid' : ''}
                    value={form.requestedAmount}
                    onChange={(e) => setForm({ ...form, requestedAmount: e.target.value })}
                  />
                  {loanValidation.errs.requestedAmount && <div className="field-error">{loanValidation.errs.requestedAmount}</div>}
                </div>
                <div>
                  <label>Term (6 – 360 Months)</label>
                  <input
                    type="number"
                    className={loanValidation.errs.termMonths ? 'input-invalid' : ''}
                    value={form.termMonths}
                    onChange={(e) => setForm({ ...form, termMonths: e.target.value })}
                  />
                  {loanValidation.errs.termMonths && <div className="field-error">{loanValidation.errs.termMonths}</div>}
                </div>
              </div>

              <div className="form-row-2">
                <div>
                  <label>Annual Income ({formatMoney(form.annualIncome)})</label>
                  <input
                    type="number"
                    className={loanValidation.errs.annualIncome ? 'input-invalid' : ''}
                    value={form.annualIncome}
                    onChange={(e) => setForm({ ...form, annualIncome: e.target.value })}
                  />
                  {loanValidation.errs.annualIncome && <div className="field-error">{loanValidation.errs.annualIncome}</div>}
                </div>
                <div>
                  <label>Credit Score (300 – 850)</label>
                  <input
                    type="number"
                    className={loanValidation.errs.creditScore ? 'input-invalid' : ''}
                    value={form.creditScore}
                    onChange={(e) => setForm({ ...form, creditScore: e.target.value })}
                  />
                  {loanValidation.errs.creditScore && <div className="field-error">{loanValidation.errs.creditScore}</div>}
                </div>
              </div>

              {loanValidation.valid && (
                <div className="preview-bar">
                  Instant Eligibility Preview: Est. EMI <strong>{formatMoney(loanValidation.estMonthly.toFixed(2))}/mo</strong> • Debt-to-Income{' '}
                  <strong>{loanValidation.estDti.toFixed(1)}%</strong>
                </div>
              )}

              <label>Supporting Financial Statements (upload .txt/.csv/.md or paste)</label>
              <input type="file" accept=".txt,.csv,.md,.json" onChange={handleDocumentUpload} style={{ marginBottom: '0.5rem' }} />
              <textarea rows="3" value={form.documentText} onChange={(e) => setForm({ ...form, documentText: e.target.value })} />
              <div className="btn-row">
                <button type="submit" className="gold" disabled={busySubmit || !loanValidation.valid}>
                  {busySubmit ? 'Submitting...' : 'Submit Application'}
                </button>
                <button type="button" className="secondary" disabled={busySubmit || !loanValidation.valid} onClick={handleSimulateLoan}>
                  Simulate Schedule &amp; Stress Test
                </button>
                <button
                  type="button"
                  className="ghost"
                  disabled={preScanBusy || !form.documentText.trim()}
                  onClick={async () => {
                    setPreScanBusy(true);
                    try {
                      const res = await api.analyzeStatement(form.documentText, auth.token);
                      setPreScanResult(res);
                      setNotice('AI Statement Pre-Scan completed.');
                    } catch (err) {
                      setError(err.message);
                    } finally {
                      setPreScanBusy(false);
                    }
                  }}
                >
                  {preScanBusy ? 'Scanning...' : 'AI Pre-Scan Statement'}
                </button>
              </div>
            </form>
            {preScanResult && (
              <div className="ai-box" style={{ marginTop: '0.85rem' }}>
                <div style={{ display: 'flex', justifyContent: 'space-between', alignItems: 'center', flexWrap: 'wrap', gap: '0.5rem' }}>
                  <strong>AI Statement Pre-Scan (Before Submit)</strong>
                  <span className={`fraud-pill ${preScanResult.readinessScore >= 70 ? 'CLEAR' : 'REVIEW_REQUIRED'}`}>
                    Readiness {preScanResult.readinessScore ?? 0}/100 ({preScanResult.verdict || 'SCANNED'})
                  </span>
                </div>
                <div style={{ marginTop: '0.4rem', fontSize: '0.83rem' }}>
                  Detected Peak Figure: <strong>{formatMoney(preScanResult.detectedPeakFigure || 0)}</strong>
                </div>
                <div style={{ marginTop: '0.3rem', fontSize: '0.82rem', color: 'var(--muted)' }}>
                  {preScanResult.aiSummary}
                </div>
              </div>
            )}
            <div style={{ display: 'flex', gap: '0.45rem', flexWrap: 'wrap', marginTop: '0.85rem', paddingTop: '0.7rem', borderTop: '1px solid var(--border)', alignItems: 'center' }}>
              <span style={{ fontSize: '0.78rem', color: 'var(--muted)', fontWeight: 600 }}>Quick Links:</span>
              <button type="button" className="ghost small" onClick={() => setActiveTab('aihub')}>ML Credit Coach &amp; Prepayment →</button>
              <button type="button" className="ghost small" onClick={() => setActiveTab('loans')}>{isStaff ? 'Underwriting Desk' : `My Applications (${loans.length})`} →</button>
              <button type="button" className="ghost small" onClick={() => setActiveTab('copilot')}>Policy Copilot →</button>
              <button type="button" className="ghost small" onClick={() => setActiveTab('profile')}>Profile &amp; Security →</button>
            </div>
            {!isStaff && (
              <div className="ai-box" style={{ marginTop: '0.85rem' }}>
                <div style={{ display: 'flex', justifyContent: 'space-between', alignItems: 'center', flexWrap: 'wrap', gap: '0.5rem' }}>
                  <strong>Applicant Pre-Qualification &amp; Document Readiness</strong>
                  <span className="role-chip">
                    Readiness: {Object.values(readinessChecklist).filter(Boolean).length * 25}%
                  </span>
                </div>
                <div style={{ display: 'flex', gap: '0.85rem', flexWrap: 'wrap', marginTop: '0.5rem', fontSize: '0.82rem' }}>
                  <label style={{ margin: 0, display: 'flex', alignItems: 'center', gap: '0.3rem' }}>
                    <input type="checkbox" checked={readinessChecklist.kyc} onChange={(e) => setReadinessChecklist({ ...readinessChecklist, kyc: e.target.checked })} style={{ width: 'auto' }} /> PAN / KYC Ready
                  </label>
                  <label style={{ margin: 0, display: 'flex', alignItems: 'center', gap: '0.3rem' }}>
                    <input type="checkbox" checked={readinessChecklist.bankStmt} onChange={(e) => setReadinessChecklist({ ...readinessChecklist, bankStmt: e.target.checked })} style={{ width: 'auto' }} /> 6-Mo Bank Statement
                  </label>
                  <label style={{ margin: 0, display: 'flex', alignItems: 'center', gap: '0.3rem' }}>
                    <input type="checkbox" checked={readinessChecklist.gstItr} onChange={(e) => setReadinessChecklist({ ...readinessChecklist, gstItr: e.target.checked })} style={{ width: 'auto' }} /> GST-3B / ITR
                  </label>
                  <label style={{ margin: 0, display: 'flex', alignItems: 'center', gap: '0.3rem' }}>
                    <input type="checkbox" checked={readinessChecklist.collateral} onChange={(e) => setReadinessChecklist({ ...readinessChecklist, collateral: e.target.checked })} style={{ width: 'auto' }} /> Collateral Valuation
                  </label>
                </div>
                {loanValidation.valid && (
                  <div style={{ marginTop: '0.45rem', fontSize: '0.81rem', color: 'var(--muted)' }}>
                    Max 50% FOIR Monthly Capacity: <strong>{formatMoney((Number(form.annualIncome) / 12) * 0.5)}/mo</strong> •{' '}
                    Pre-Screen: <strong style={{ color: loanValidation.estDti <= 43 && Number(form.creditScore) >= 680 ? 'var(--emerald)' : 'var(--gold)' }}>
                      {loanValidation.estDti <= 43 && Number(form.creditScore) >= 680 ? 'HIGH APPROVAL ODDS' : 'UNDERWRITER REVIEW LIKELY'}
                    </strong>
                  </div>
                )}
                {(() => {
                  const monthlyInc = Math.max(1, Number(form.annualIncome || 0) / 12);
                  const existingDebt = Math.max(0, Number(existingMonthlyDebt || 0));
                  const safeEmiCap = Math.max(0, monthlyInc * 0.43 - existingDebt);
                  const term = Math.max(6, Math.min(360, Number(form.termMonths || 36)));
                  const score = Number(form.creditScore || 720);
                  const annualRate = score >= 740 ? 0.065 : score >= 680 ? 0.095 : 0.145;
                  const r = annualRate / 12;
                  const factor = Math.pow(1 + r, term);
                  const maxSafeLoan = safeEmiCap > 0 ? Math.round(safeEmiCap * ((factor - 1) / (r * factor))) : 0;
                  const reqAmt = Math.max(1000, Number(form.requestedAmount || 35000));
                  const calcRow = (t) => {
                    const f = Math.pow(1 + r, t);
                    const emi = (reqAmt * r * f) / Math.max(1e-9, f - 1);
                    return { term: t, emi, totalInt: Math.max(0, emi * t - reqAmt) };
                  };
                  const rows = [Math.max(6, term - 12), term, Math.min(360, term + 12)]
                    .filter((v, idx, arr) => arr.indexOf(v) === idx)
                    .map(calcRow);
                  return (
                    <div style={{ marginTop: '0.75rem', paddingTop: '0.65rem', borderTop: '1px solid var(--border)' }}>
                      <div style={{ display: 'flex', justifyContent: 'space-between', alignItems: 'center', flexWrap: 'wrap', gap: '0.5rem', marginBottom: '0.45rem' }}>
                        <strong style={{ fontSize: '0.84rem' }}>Safe Loan Affordability &amp; Tenure Comparison</strong>
                        <div style={{ display: 'flex', gap: '0.4rem', alignItems: 'center', fontSize: '0.8rem' }}>
                          <span>Existing Monthly EMI:</span>
                          <input
                            type="number"
                            min="0"
                            style={{ width: '95px', padding: '0.25rem 0.4rem' }}
                            value={existingMonthlyDebt}
                            onChange={(e) => setExistingMonthlyDebt(e.target.value)}
                          />
                        </div>
                      </div>
                      <div style={{ display: 'flex', justifyContent: 'space-between', alignItems: 'center', flexWrap: 'wrap', gap: '0.5rem', fontSize: '0.82rem', marginBottom: '0.5rem' }}>
                        <span>
                          Max Safe Loan (43% DTI cap): <strong style={{ color: 'var(--emerald)' }}>{formatMoney(maxSafeLoan)}</strong> (Safe EMI up to {formatMoney(safeEmiCap)}/mo)
                        </span>
                        {maxSafeLoan >= 1000 && (
                          <button
                            type="button"
                            className="ghost small"
                            onClick={() => {
                              setForm((f) => ({ ...f, requestedAmount: String(Math.min(5000000, maxSafeLoan)) }));
                              setNotice(`Applied Max Safe Loan Amount (${formatMoney(maxSafeLoan)}) to form.`);
                            }}
                          >
                            Use Safe Amount
                          </button>
                        )}
                      </div>
                      <div style={{ display: 'grid', gridTemplateColumns: 'repeat(auto-fit, minmax(150px, 1fr))', gap: '0.45rem' }}>
                        {rows.map((row) => (
                          <div key={row.term} style={{ padding: '0.45rem 0.6rem', border: `1px solid ${row.term === term ? 'var(--gold)' : 'var(--border)'}`, borderRadius: '6px', fontSize: '0.78rem' }}>
                            <div style={{ fontWeight: 700 }}>{row.term} Months {row.term === term ? '(Selected)' : ''}</div>
                            <div>EMI: <strong>{formatMoney(row.emi)}/mo</strong></div>
                            <div style={{ color: 'var(--muted)' }}>Total Interest: {formatMoney(row.totalInt)}</div>
                          </div>
                        ))}
                      </div>
                    </div>
                  );
                })()}
              </div>
            )}
            {simulation && (
              <div className="ai-box" style={{ marginTop: '1rem' }}>
                <div style={{ display: 'flex', justifyContent: 'space-between', alignItems: 'center', flexWrap: 'wrap', gap: '0.5rem' }}>
                  <strong>Risk-Based Pricing &amp; +200bps Stress Test</strong>
                  <span className={`fraud-pill ${simulation.passesStressTest ? 'CLEAR' : 'HIGH_FRAUD_RISK'}`}>
                    {simulation.passesStressTest ? 'PASSES STRESS TEST' : 'STRESS DTI > 43%'}
                  </span>
                </div>
                <div style={{ marginTop: '0.5rem', fontSize: '0.84rem' }}>
                  EMI: <strong>{formatMoney(simulation.monthlyEmi)}/mo</strong> • Offered APR: <strong>{simulation.offeredApr}%</strong> • Total Interest:{' '}
                  <strong>{formatMoney(simulation.totalInterest)}</strong> • Stressed DTI: <strong>{simulation.stressedDtiPercent}%</strong>
                </div>
                <div style={{ marginTop: '0.4rem', fontSize: '0.82rem', color: 'var(--gold)' }}>
                  {simulation.counterOfferGuidance}
                </div>
                {gqlSim && (
                  <div style={{ marginTop: '0.55rem', paddingTop: '0.55rem', borderTop: '1px solid var(--border)', fontSize: '0.81rem' }}>
                    <strong>GraphQL Risk Microservice (5,000-Trial Monte Carlo):</strong> PD <strong>{gqlSim.probabilityOfDefaultPct}%</strong> • ECL{' '}
                    <strong>{formatMoney(gqlSim.expectedCreditLoss)}</strong> • 99% VaR{' '}
                    <strong>{formatMoney(gqlSim.creditVar99)}</strong> • RAROC <strong>{gqlSim.rarocPercent}%</strong> ({gqlSim.capitalVerdict})
                  </div>
                )}
                {previewMl && (
                  <div style={{ marginTop: '0.45rem', paddingTop: '0.45rem', borderTop: '1px solid var(--border)', fontSize: '0.81rem' }}>
                    <strong>ML Credit Intelligence ({previewMl.source}):</strong> ML PD <strong>{previewMl.mlProbabilityOfDefault}%</strong> • Grade{' '}
                    <strong>{previewMl.mlCreditGrade}</strong> • Verdict <strong>{previewMl.recommendedDecision}</strong>
                    {previewMl.anomaly?.isAnomaly ? ' • ⚠ Anomaly Flagged' : ''}
                  </div>
                )}
                <div style={{ display: 'grid', gap: '0.4rem', marginTop: '0.75rem' }}>
                  {simulation.schedule.map((yr) => {
                    const tot = Math.max(1, Number(yr.principalPaid) + Number(yr.interestPaid));
                    const pPct = Math.round((Number(yr.principalPaid) / tot) * 100);
                    return (
                      <div key={yr.year} style={{ fontSize: '0.78rem' }}>
                        <div style={{ display: 'flex', justifyContent: 'space-between' }}>
                          <span>Year {yr.year}</span>
                          <span>Principal {formatMoney(yr.principalPaid)} • Interest {formatMoney(yr.interestPaid)} • Bal {formatMoney(yr.endingBalance)}</span>
                        </div>
                        <div style={{ height: '7px', borderRadius: '999px', background: 'rgba(239, 68, 68, 0.35)', overflow: 'hidden', marginTop: '3px' }}>
                          <div style={{ width: `${pPct}%`, height: '100%', background: 'var(--emerald)' }} />
                        </div>
                      </div>
                    );
                  })}
                </div>
              </div>
            )}
          </section>
          )}

          {activeTab === 'copilot' && (
          <section className="card">
            <div className="card-header">
              <h2>Credit Policy Copilot</h2>
              <span style={{ fontSize: '0.78rem', color: 'var(--muted)' }}>Compliance &amp; Underwriting Guidance</span>
            </div>
            <form onSubmit={handleAskPolicy}>
              <label>Ask internal credit, DTI, or KYC policy guidelines</label>
              <textarea rows="3" value={policyQuestion} onChange={(e) => setPolicyQuestion(e.target.value)} required />
              <div className="btn-row">
                <button type="submit" disabled={busyPolicy}>{busyPolicy ? 'Generating...' : 'Ask Copilot'}</button>
              </div>
            </form>
            {policyAnswer && (
              <div className="ai-box">
                <strong>Policy Guidance:</strong>
                <p style={{ margin: '0.4rem 0' }}>{policyAnswer.answer}</p>
                <strong>Citations:</strong> {policyAnswer.sourceReferences.join(' • ')}
              </div>
            )}
            {canManagePolicies && (
              <form onSubmit={handleAddPolicy} style={{ marginTop: '1rem', borderTop: '1px solid var(--border)', paddingTop: '0.75rem' }}>
                <label>Publish Internal Credit Policy</label>
                <div className="form-row-2">
                  <input placeholder="Policy Title" value={newPolicy.title} onChange={(e) => setNewPolicy({ ...newPolicy, title: e.target.value })} required />
                  <input placeholder="Reference ID (e.g. POL-SME-401)" value={newPolicy.sourceReference} onChange={(e) => setNewPolicy({ ...newPolicy, sourceReference: e.target.value })} required />
                </div>
                <textarea rows="2" style={{ marginTop: '0.5rem' }} placeholder="Policy rules..." value={newPolicy.content} onChange={(e) => setNewPolicy({ ...newPolicy, content: e.target.value })} required />
                <div className="btn-row">
                  <button type="submit" className="secondary small">Add to Policy Vault</button>
                </div>
              </form>
            )}
          </section>
          )}
        </div>
        )}

        {activeTab === 'loans' && (
        <section className="card">
          <div className="card-header">
            <h2>{isStaff ? 'Underwriting Desk' : 'My Credit Applications'}</h2>
            <div style={{ display: 'flex', gap: '0.5rem', alignItems: 'center', flexWrap: 'wrap' }}>
              <button type="button" className="ghost small" onClick={handleExportCsv} disabled={loans.length === 0}>
                Export CSV
              </button>
              {isStaff && (
                <select
                  style={{ width: '190px' }}
                  value={statusFilter}
                  onChange={(e) => { setStatusFilter(e.target.value); setPage(0); }}
                >
                  <option value="">All Statuses</option>
                  <option value="SUBMITTED">SUBMITTED</option>
                  <option value="UNDER_REVIEW">UNDER_REVIEW</option>
                  <option value="APPROVED">APPROVED</option>
                  <option value="REJECTED">REJECTED</option>
                  <option value="CANCELLED">CANCELLED</option>
                </select>
              )}
            </div>
          </div>
          <div className="table-wrap">
            <table>
              <thead>
                <tr>
                  <th>Ref</th>
                  <th>Applicant</th>
                  <th>Facility Purpose</th>
                  <th>Requested</th>
                  <th>Credit Index</th>
                  <th>Risk Shield</th>
                  <th>Tier &amp; APR</th>
                  <th>DTI</th>
                  <th>Status</th>
                  <th>Actions</th>
                </tr>
              </thead>
              <tbody>
                {loans.map((loan) => (
                  <tr key={loan.id}>
                    <td><strong>#{loan.id}</strong></td>
                    <td>{loan.applicantName}</td>
                    <td>{loan.loanPurpose}</td>
                    <td>{formatMoney(loan.requestedAmount)}</td>
                    <td><strong>{loan.intelliScore}/100</strong></td>
                    <td>
                      <span className={`fraud-pill ${loan.fraudVerdict || 'CLEAR'}`}>
                        {loan.fraudVerdict || 'CLEAR'} ({loan.fraudRiskScore ?? 0})
                      </span>
                    </td>
                    <td>
                      <span className={`grade-pill ${loan.riskGrade}`}>{loan.riskGrade}</span>{' '}
                      <span style={{ color: 'var(--muted)', fontSize: '0.82rem' }}>{loan.recommendedApr}%</span>
                    </td>
                    <td>{loan.estimatedDtiPercent}%</td>
                    <td><span className={`badge ${loan.status}`}>{loan.status}</span></td>
                    <td>
                      <div className="btn-row" style={{ marginTop: 0 }}>
                        <button className="ghost small" onClick={() => handleInspect(loan)}>Dossier</button>
                        {!isStaff && (loan.status === 'SUBMITTED' || loan.status === 'UNDER_REVIEW') && (
                          <button className="danger small" onClick={() => handleCancelLoan(loan.id)}>Withdraw</button>
                        )}
                        {isStaff && (
                          <>
                            {officers.length > 0 && !loan.assignedOfficerId && (
                              <button className="secondary small" onClick={() => handleAssignOfficer(loan.id, officers[0].id)}>
                                Assign
                              </button>
                            )}
                            <button className="small" disabled={busy} onClick={() => handleAnalyze(loan)}>AI Brief</button>
                            {canDecide && (loan.status === 'SUBMITTED' || loan.status === 'UNDER_REVIEW') && (
                              <button className="gold small" disabled={busy} onClick={() => handleAutoDecide(loan.id)}>Auto-Decide</button>
                            )}
                            {canDecide && (
                              <>
                                <button className="success small" onClick={() => handleDecision(loan.id, 'APPROVED')}>Approve</button>
                                <button className="danger small" onClick={() => handleDecision(loan.id, 'REJECTED')}>Decline</button>
                              </>
                            )}
                          </>
                        )}
                      </div>
                    </td>
                  </tr>
                ))}
                {loans.length === 0 && (
                  <tr><td colSpan="10" style={{ textAlign: 'center', color: 'var(--muted)', padding: '1.5rem' }}>No loan applications yet. Submit one above!</td></tr>
                )}
              </tbody>
            </table>
          </div>
          <div className="btn-row" style={{ justifyContent: 'space-between', alignItems: 'center' }}>
            <span style={{ fontSize: '0.84rem', color: 'var(--muted)' }}>
              Page {page + 1} of {totalPages}
            </span>
            <div style={{ display: 'flex', gap: '0.5rem' }}>
              <button className="ghost small" disabled={page === 0} onClick={() => setPage((p) => Math.max(0, p - 1))}>
                Previous
              </button>
              <button className="ghost small" disabled={page + 1 >= totalPages} onClick={() => setPage((p) => p + 1)}>
                Next
              </button>
            </div>
          </div>
          {!isStaff && loans.some((l) => l.status === 'DOCUMENT_VERIFICATION' || l.status === 'APPROVED') && (
            <div style={{ marginTop: '0.75rem', paddingTop: '0.65rem', borderTop: '1px solid var(--border)', display: 'flex', gap: '0.5rem', flexWrap: 'wrap', alignItems: 'center' }}>
              <strong style={{ fontSize: '0.8rem', color: 'var(--gold)' }}>Action Inbox:</strong>
              {loans
                .filter((l) => l.status === 'DOCUMENT_VERIFICATION' || l.status === 'APPROVED')
                .slice(0, 3)
                .map((l) => (
                  <button
                    key={l.id}
                    type="button"
                    className="ghost small"
                    onClick={() => { setActiveTab('loans'); handleInspect(l); }}
                  >
                    #{l.id} {l.status === 'DOCUMENT_VERIFICATION' ? 'Upload Requested Docs →' : 'Sanction Ready / e-Sign →'}
                  </button>
                ))}
            </div>
          )}
        </section>
        )}

        {activeTab === 'loans' && selectedLoan && (
          <section className="card">
            <div className="card-header">
              <h2>Underwriting Dossier — #{selectedLoan.id}</h2>
              <div style={{ display: 'flex', gap: '0.5rem' }}>
                <button className="secondary small" onClick={handleDownloadKfs}>Download KFS</button>
                <button className="secondary small" onClick={() => window.print()}>Print Dossier</button>
                <button className="ghost small" onClick={() => setSelectedLoan(null)}>Close</button>
              </div>
            </div>
            <div className="kpi-grid" style={{ marginBottom: '0.75rem' }}>
              <div className="kpi-card">
                <div className="kpi-label">Credit Index</div>
                <div className="kpi-value">{selectedLoan.intelliScore}/100</div>
              </div>
              <div className="kpi-card">
                <div className="kpi-label">Risk Tier</div>
                <div className="kpi-value">{selectedLoan.riskGrade}</div>
              </div>
              <div className="kpi-card">
                <div className="kpi-label">Est. DTI</div>
                <div className="kpi-value">{selectedLoan.estimatedDtiPercent}%</div>
              </div>
              <div className="kpi-card">
                <div className="kpi-label">Offered APR</div>
                <div className="kpi-value">{selectedLoan.recommendedApr}%</div>
              </div>
              <div className="kpi-card">
                <div className="kpi-label">System Verdict</div>
                <div className="kpi-value" style={{ fontSize: '0.95rem' }}>{selectedLoan.recommendation || 'PENDING'}</div>
              </div>
              <div className="kpi-card">
                <div className="kpi-label">Risk Shield</div>
                <div className="kpi-value" style={{ fontSize: '0.95rem' }}>{selectedLoan.fraudVerdict || 'CLEAR'} ({selectedLoan.fraudRiskScore ?? 0}/100)</div>
              </div>
              <div className="kpi-card">
                <div className="kpi-label">Relationship Officer</div>
                <div className="kpi-value" style={{ fontSize: '0.95rem' }}>{selectedLoan.assignedOfficerName || 'Unassigned'}</div>
              </div>
            </div>
            {selectedLoan.fraudFlags && selectedLoan.fraudFlags !== 'NONE' && (
              <div className="alert error" style={{ marginBottom: '0.75rem' }}>
                <span><strong>Risk Shield Signals:</strong> {selectedLoan.fraudFlags}</span>
              </div>
            )}
            {selectedLoan.decisionNotes && (
              <div className="preview-bar" style={{ marginBottom: '0.75rem' }}>
                <strong>Officer / Underwriter Note:</strong> {selectedLoan.decisionNotes}
              </div>
            )}
            {!isStaff && (
              <div className="ai-box" style={{ marginBottom: '0.9rem' }}>
                <div style={{ display: 'flex', justifyContent: 'space-between', alignItems: 'center', flexWrap: 'wrap', gap: '0.5rem', marginBottom: '0.55rem' }}>
                  <strong>Live Application Stage Tracker</strong>
                  <span className={`badge ${selectedLoan.status}`}>{selectedLoan.status}</span>
                </div>
                <div style={{ display: 'grid', gridTemplateColumns: 'repeat(auto-fit, minmax(150px, 1fr))', gap: '0.5rem', fontSize: '0.79rem' }}>
                  <div style={{ padding: '0.45rem 0.6rem', border: '1px solid var(--emerald)', borderRadius: '6px' }}>
                    <div style={{ fontWeight: 600 }}>1. Submitted</div>
                    <div style={{ color: 'var(--muted)' }}>AI Pre-Screen &amp; Risk Shield Done</div>
                  </div>
                  <div style={{ padding: '0.45rem 0.6rem', border: `1px solid ${selectedLoan.assignedOfficerName || selectedLoan.status !== 'SUBMITTED' ? 'var(--gold)' : 'var(--border)'}`, borderRadius: '6px' }}>
                    <div style={{ fontWeight: 600 }}>2. Loan Officer</div>
                    <div style={{ color: 'var(--muted)' }}>{selectedLoan.assignedOfficerName ? `Officer: ${selectedLoan.assignedOfficerName}` : 'Pending Assignment / Verification'}</div>
                  </div>
                  <div style={{ padding: '0.45rem 0.6rem', border: `1px solid ${selectedLoan.status === 'UNDER_REVIEW' || selectedLoan.status === 'APPROVED' || selectedLoan.status === 'REJECTED' ? 'var(--gold)' : 'var(--border)'}`, borderRadius: '6px' }}>
                    <div style={{ fontWeight: 600 }}>3. Underwriter</div>
                    <div style={{ color: 'var(--muted)' }}>{selectedLoan.status === 'UNDER_REVIEW' ? 'Active Risk & Policy Review' : selectedLoan.status === 'APPROVED' || selectedLoan.status === 'REJECTED' ? 'Review Completed' : 'Awaiting Officer Forward'}</div>
                  </div>
                  <div style={{ padding: '0.45rem 0.6rem', border: `1px solid ${selectedLoan.status === 'APPROVED' ? 'var(--emerald)' : selectedLoan.status === 'REJECTED' ? '#f87171' : 'var(--border)'}`, borderRadius: '6px' }}>
                    <div style={{ fontWeight: 600 }}>4. Final Decision</div>
                    <div style={{ color: 'var(--muted)' }}>{selectedLoan.status === 'APPROVED' ? 'Sanctioned — Download KFS' : selectedLoan.status === 'REJECTED' ? 'Declined' : 'Pending Final Sign-off'}</div>
                  </div>
                </div>
                {(selectedLoan.status === 'SUBMITTED' || selectedLoan.status === 'DOCUMENT_VERIFICATION' || selectedLoan.status === 'UNDER_REVIEW') && (
                  <div style={{ marginTop: '0.75rem', paddingTop: '0.65rem', borderTop: '1px solid var(--border)' }}>
                    <label>
                      {selectedLoan.status === 'DOCUMENT_VERIFICATION'
                        ? 'Action Required: Submit Requested KYC / GST / Bank Documents'
                        : 'Upload Supplemental Financial or KYC Documents for Loan Officer'}
                    </label>
                    <textarea
                      rows="2"
                      placeholder="Paste GST-3B summary, ITR details, or bank statement notes for your Loan Officer..."
                      value={applicantDocsText}
                      onChange={(e) => setApplicantDocsText(e.target.value)}
                    />
                    <div className="btn-row">
                      <button
                        type="button"
                        className="gold small"
                        disabled={applicantDocsBusy || !applicantDocsText.trim()}
                        onClick={async () => {
                          setApplicantDocsBusy(true);
                          try {
                            const updated = await api.submitApplicantDocuments(selectedLoan.id, applicantDocsText, auth.token);
                            setSelectedLoan(updated);
                            setApplicantDocsText('');
                            setNotice(`Supplemental documents submitted for Loan #${updated.id}. Loan Officer & Underwriter notified.`);
                            await loadLoans();
                          } catch (err) {
                            setError(err.message);
                          } finally {
                            setApplicantDocsBusy(false);
                          }
                        }}
                      >
                        {applicantDocsBusy ? 'Submitting...' : 'Submit Documents to Loan Officer'}
                      </button>
                    </div>
                  </div>
                )}
              </div>
            )}
            {isStaff && (
              <div style={{ display: 'flex', gap: '0.5rem', flexWrap: 'wrap', marginBottom: '0.9rem', alignItems: 'center' }}>
                <input
                  style={{ flex: 1, minWidth: '220px' }}
                  placeholder={canDecide ? 'Enter underwriting rationale (e.g. Approved per POL-CR-101)...' : 'Enter Loan Officer appraisal / document verification note...'}
                  value={decisionNoteInput}
                  onChange={(e) => setDecisionNoteInput(e.target.value)}
                />
                <button className="secondary small" onClick={() => handleDecision(selectedLoan.id, 'DOCUMENT_VERIFICATION', decisionNoteInput)}>Request Docs</button>
                <button className="secondary small" onClick={() => handleDecision(selectedLoan.id, 'UNDER_REVIEW', decisionNoteInput)}>Forward to Underwriter</button>
                {canDecide && (
                  <>
                    <button className="success small" onClick={() => handleDecision(selectedLoan.id, 'APPROVED', decisionNoteInput)}>Approve</button>
                    <button className="danger small" onClick={() => handleDecision(selectedLoan.id, 'REJECTED', decisionNoteInput)}>Decline</button>
                  </>
                )}
              </div>
            )}
            {isStaff && (
              <div className="ai-box" style={{ marginBottom: '0.9rem' }}>
                <div style={{ display: 'flex', justifyContent: 'space-between', alignItems: 'center', flexWrap: 'wrap', gap: '0.5rem', marginBottom: '0.6rem' }}>
                  <strong>Loan Officer Credit Appraisal: Spreading, GST-Bank-ITR &amp; Collateral</strong>
                  {appraisalData && (
                    <div style={{ display: 'flex', gap: '0.4rem', flexWrap: 'wrap' }}>
                      <span className={`fraud-pill ${appraisalData.dscr >= 1.25 ? 'CLEAR' : 'HIGH_FRAUD_RISK'}`}>DSCR {appraisalData.dscr}x</span>
                      <span className="role-chip">ICR {appraisalData.icr}x • TOL/TNW {appraisalData.tolToTnw}x</span>
                      <span className={`fraud-pill ${appraisalData.gstBankVariancePct <= 15 ? 'CLEAR' : 'REVIEW_REQUIRED'}`}>
                        {appraisalData.earningsQualityVerdict} ({appraisalData.gstBankVariancePct}%)
                      </span>
                      <span className="role-chip">{appraisalData.earlyWarningStatus}</span>
                    </div>
                  )}
                </div>
                <div className="form-row-2">
                  <div>
                    <label>EBITDA ($)</label>
                    <input type="number" value={appraisalForm.ebitdaUsd} onChange={(e) => setAppraisalForm({ ...appraisalForm, ebitdaUsd: Number(e.target.value) })} />
                  </div>
                  <div>
                    <label>Annual Debt Service ($)</label>
                    <input type="number" value={appraisalForm.annualDebtServiceUsd} onChange={(e) => setAppraisalForm({ ...appraisalForm, annualDebtServiceUsd: Number(e.target.value) })} />
                  </div>
                </div>
                <div className="form-row-2" style={{ marginTop: '0.35rem' }}>
                  <div>
                    <label>GST Turnover ($)</label>
                    <input type="number" value={appraisalForm.gstTurnoverUsd} onChange={(e) => setAppraisalForm({ ...appraisalForm, gstTurnoverUsd: Number(e.target.value) })} />
                  </div>
                  <div>
                    <label>Bank Credits ($) vs ITR ($)</label>
                    <div className="otp-inline-row">
                      <input type="number" value={appraisalForm.bankCreditsUsd} onChange={(e) => setAppraisalForm({ ...appraisalForm, bankCreditsUsd: Number(e.target.value) })} placeholder="Bank" />
                      <input type="number" value={appraisalForm.itrIncomeUsd} onChange={(e) => setAppraisalForm({ ...appraisalForm, itrIncomeUsd: Number(e.target.value) })} placeholder="ITR" />
                    </div>
                  </div>
                </div>
                <div className="form-row-2" style={{ marginTop: '0.35rem' }}>
                  <div>
                    <label>Collateral Type &amp; Market Value ($)</label>
                    <div className="otp-inline-row">
                      <select value={appraisalForm.collateralType} onChange={(e) => setAppraisalForm({ ...appraisalForm, collateralType: e.target.value })}>
                        <option value="MACHINERY">MACHINERY (35% haircut)</option>
                        <option value="PROPERTY">PROPERTY (25% haircut)</option>
                        <option value="LIQUID_FD">LIQUID_FD (10% haircut)</option>
                        <option value="NONE">UNSECURED</option>
                      </select>
                      <input type="number" value={appraisalForm.collateralMarketValueUsd} onChange={(e) => setAppraisalForm({ ...appraisalForm, collateralMarketValueUsd: Number(e.target.value) })} />
                    </div>
                  </div>
                  <div>
                    <label>Early Warning (DPD) &amp; Security Perfection</label>
                    <div className="otp-inline-row">
                      <input type="number" min="0" value={appraisalForm.overdueDays} onChange={(e) => setAppraisalForm({ ...appraisalForm, overdueDays: Number(e.target.value) })} placeholder="DPD days" />
                      <label style={{ margin: 0, display: 'flex', alignItems: 'center', gap: '0.25rem', fontSize: '0.78rem' }}>
                        <input type="checkbox" checked={appraisalForm.cersaiRegistered} onChange={(e) => setAppraisalForm({ ...appraisalForm, cersaiRegistered: e.target.checked })} style={{ width: 'auto' }} /> CERSAI
                      </label>
                      <label style={{ margin: 0, display: 'flex', alignItems: 'center', gap: '0.25rem', fontSize: '0.78rem' }}>
                        <input type="checkbox" checked={appraisalForm.titleClear} onChange={(e) => setAppraisalForm({ ...appraisalForm, titleClear: e.target.checked })} style={{ width: 'auto' }} /> Title Clear
                      </label>
                    </div>
                  </div>
                </div>
                <div className="btn-row">
                  <button
                    type="button"
                    className="gold small"
                    onClick={async () => {
                      try {
                        const rep = await api.runAppraisal(selectedLoan.id, appraisalForm, auth.token);
                        setAppraisalData(rep);
                        setEditableMemo(rep.creditMemoDraft);
                        setNotice(`Credit Appraisal & CAM updated for Loan #${selectedLoan.id} (${rep.internalRating}).`);
                      } catch (err) {
                        setError(err.message);
                      }
                    }}
                  >
                    Recompute Spreading &amp; Generate Credit Memo
                  </button>
                </div>
                {editableMemo && (
                  <div style={{ marginTop: '0.65rem' }}>
                    <label>Editable Credit Appraisal Memorandum (CAM)</label>
                    <textarea rows="8" value={editableMemo} onChange={(e) => setEditableMemo(e.target.value)} />
                    <div style={{ fontSize: '0.76rem', color: 'var(--muted)', marginTop: '0.25rem' }}>
                      {appraisalData?.humanReviewStatement}
                    </div>
                  </div>
                )}
              </div>
            )}
            {canDecide && workbenchData && (
              <div className="ai-box" style={{ marginBottom: '0.9rem', borderColor: 'rgba(212, 168, 83, 0.45)' }}>
                <div style={{ display: 'flex', justifyContent: 'space-between', alignItems: 'center', flexWrap: 'wrap', gap: '0.5rem', marginBottom: '0.6rem' }}>
                  <div>
                    <strong>Underwriter Decision Studio (AI/ML &amp; Policy Workbench)</strong>
                    <div style={{ fontSize: '0.76rem', color: 'var(--muted)' }}>
                      ML Source: {workbenchData.mlSource} • Recommended Action: <strong>{workbenchData.recommendedAction}</strong>
                    </div>
                  </div>
                  <div style={{ display: 'flex', gap: '0.4rem', flexWrap: 'wrap', alignItems: 'center' }}>
                    <button
                      type="button"
                      className={workbenchMode === 'STANDARD' ? 'gold small' : 'ghost small'}
                      onClick={async () => {
                        setWorkbenchMode('STANDARD');
                        setWorkbenchBusy(true);
                        try {
                          const rep = await api.runUnderwriterWorkbench(selectedLoan.id, { ...appraisalForm, ...workbenchForm, mode: 'STANDARD' }, auth.token);
                          setWorkbenchData(rep);
                        } catch (err) { setError(err.message); } finally { setWorkbenchBusy(false); }
                      }}
                    >
                      Standard Review (Core)
                    </button>
                    <button
                      type="button"
                      className={workbenchMode === 'DEEP_DIVE' ? 'gold small' : 'ghost small'}
                      onClick={async () => {
                        setWorkbenchMode('DEEP_DIVE');
                        setWorkbenchBusy(true);
                        try {
                          const rep = await api.runUnderwriterWorkbench(selectedLoan.id, { ...appraisalForm, ...workbenchForm, mode: 'DEEP_DIVE' }, auth.token);
                          setWorkbenchData(rep);
                        } catch (err) { setError(err.message); } finally { setWorkbenchBusy(false); }
                      }}
                    >
                      Deep-Dive Commercial (Advanced)
                    </button>
                  </div>
                </div>

                <div style={{ display: 'flex', gap: '0.45rem', flexWrap: 'wrap', marginBottom: '0.6rem' }}>
                  <span className="role-chip">Facility: {workbenchData.recommendedFacilityType}</span>
                  <span className="role-chip">Risk-Adj APR: {workbenchData.riskAdjustedAprPct}%</span>
                  <span className="role-chip">ML PD: {workbenchData.mlBasePdPct}%</span>
                  <span className="role-chip">RAROC: {workbenchData.rarocPercent}%</span>
                  <span className={`fraud-pill ${workbenchData.committeeEscalationRequired ? 'REVIEW_REQUIRED' : 'CLEAR'}`}>
                    {workbenchData.committeeEscalationRequired ? 'CREDIT COMMITTEE ESCALATION' : 'DELEGATED AUTHORITY OK'}
                  </span>
                </div>

                <div className="form-row-2" style={{ marginBottom: '0.5rem' }}>
                  <div>
                    <label>Core Verification Checkboxes</label>
                    <div className="otp-inline-row" style={{ marginTop: '0.25rem' }}>
                      <label style={{ margin: 0, display: 'flex', alignItems: 'center', gap: '0.25rem', fontSize: '0.78rem' }}>
                        <input type="checkbox" checked={workbenchForm.kycVerified} onChange={(e) => setWorkbenchForm({ ...workbenchForm, kycVerified: e.target.checked })} style={{ width: 'auto' }} /> KYC
                      </label>
                      <label style={{ margin: 0, display: 'flex', alignItems: 'center', gap: '0.25rem', fontSize: '0.78rem' }}>
                        <input type="checkbox" checked={workbenchForm.incomeDocsVerified} onChange={(e) => setWorkbenchForm({ ...workbenchForm, incomeDocsVerified: e.target.checked })} style={{ width: 'auto' }} /> ITR/Income
                      </label>
                      <label style={{ margin: 0, display: 'flex', alignItems: 'center', gap: '0.25rem', fontSize: '0.78rem' }}>
                        <input type="checkbox" checked={workbenchForm.bankStatementVerified} onChange={(e) => setWorkbenchForm({ ...workbenchForm, bankStatementVerified: e.target.checked })} style={{ width: 'auto' }} /> Bank Stmt
                      </label>
                    </div>
                  </div>
                  <div>
                    <label>Group Exposure ($) &amp; Exception Justification</label>
                    <div className="otp-inline-row">
                      <input type="number" value={workbenchForm.borrowerGroupExposureUsd} onChange={(e) => setWorkbenchForm({ ...workbenchForm, borrowerGroupExposureUsd: Number(e.target.value) })} placeholder="Group Exposure" />
                      <input type="text" value={workbenchForm.deviationJustification} onChange={(e) => setWorkbenchForm({ ...workbenchForm, deviationJustification: e.target.value })} placeholder="Deviation rationale (if any)" />
                    </div>
                  </div>
                </div>

                <div className="btn-row" style={{ marginBottom: '0.6rem' }}>
                  <button
                    type="button"
                    className="secondary small"
                    disabled={workbenchBusy}
                    onClick={async () => {
                      setWorkbenchBusy(true);
                      try {
                        const rep = await api.runUnderwriterWorkbench(selectedLoan.id, { ...appraisalForm, ...workbenchForm, mode: workbenchMode }, auth.token);
                        setWorkbenchData(rep);
                        setNotice(`Underwriter ${workbenchMode} evaluation refreshed (${rep.recommendedAction}).`);
                      } catch (err) { setError(err.message); } finally { setWorkbenchBusy(false); }
                    }}
                  >
                    {workbenchBusy ? 'Running AI/ML...' : 'Re-Run Underwriter AI/ML'}
                  </button>
                  <button
                    type="button"
                    className="ghost small"
                    onClick={() => {
                      setDecisionNoteInput(workbenchData.underwritingNoteDraft.slice(0, 480));
                      setNotice('Underwriting rationale copied into Decision Note.');
                    }}
                  >
                    Use Draft as Decision Note
                  </button>
                </div>

                {Array.isArray(workbenchData.policyGates) && (
                  <div style={{ display: 'grid', gridTemplateColumns: 'repeat(auto-fit, minmax(210px, 1fr))', gap: '0.45rem', marginBottom: '0.6rem' }}>
                    {workbenchData.policyGates.map((g) => (
                      <div key={g.code} style={{ padding: '0.45rem 0.6rem', border: '1px solid var(--border)', borderRadius: '6px', fontSize: '0.78rem' }}>
                        <div style={{ display: 'flex', justifyContent: 'space-between', fontWeight: 600 }}>
                          <span>{g.code}</span>
                          <span style={{ color: g.passed ? 'var(--emerald)' : '#f87171' }}>{g.passed ? 'PASS' : 'FLAG'}</span>
                        </div>
                        <div style={{ color: 'var(--muted)', marginTop: '0.15rem' }}>{g.detail}</div>
                      </div>
                    ))}
                  </div>
                )}

                {workbenchMode === 'DEEP_DIVE' && Array.isArray(workbenchData.stressMatrix) && workbenchData.stressMatrix.length > 0 && (
                  <div style={{ display: 'grid', gridTemplateColumns: 'repeat(auto-fit, minmax(190px, 1fr))', gap: '0.45rem', marginBottom: '0.6rem' }}>
                    {workbenchData.stressMatrix.map((sc) => (
                      <div key={sc.scenario} style={{ padding: '0.45rem 0.6rem', border: '1px solid var(--border)', borderRadius: '6px', fontSize: '0.78rem' }}>
                        <div style={{ fontWeight: 600 }}>{sc.scenario}</div>
                        <div>Stressed DSCR: <strong>{sc.stressedDscr}x</strong> • PD: <strong>{sc.stressedPdPct}%</strong> ({sc.grade})</div>
                      </div>
                    ))}
                  </div>
                )}

                {Array.isArray(workbenchData.forensicSignals) && workbenchData.forensicSignals.length > 0 && (
                  <div style={{ fontSize: '0.79rem', color: 'var(--muted)', marginBottom: '0.45rem' }}>
                    <strong>Forensic &amp; Anomaly Signals:</strong> {workbenchData.forensicSignals.join(' • ')}
                  </div>
                )}

                <div style={{ fontSize: '0.76rem', color: 'var(--muted)' }}>
                  {workbenchData.humanSignOffStatement}
                </div>
              </div>
            )}
            {riskSim && (
              <div className="ai-box" style={{ marginBottom: '0.9rem' }}>
                <div style={{ display: 'flex', justifyContent: 'space-between', alignItems: 'center', flexWrap: 'wrap', gap: '0.5rem' }}>
                  <strong>Basel III Monte Carlo Credit Risk (1,000 Trials)</strong>
                  <span className={`fraud-pill ${riskSim.capitalVerdict === 'CAPITAL_EFFICIENT' ? 'CLEAR' : riskSim.capitalVerdict === 'MARGINAL_SPREAD' ? 'REVIEW_REQUIRED' : 'HIGH_FRAUD_RISK'}`}>
                    {riskSim.capitalVerdict}
                  </span>
                </div>
                <div style={{ marginTop: '0.5rem', fontSize: '0.86rem' }}>
                  PD: <strong>{riskSim.probabilityOfDefaultPct}%</strong> • LGD: <strong>{riskSim.lossGivenDefaultPct}%</strong> • Expected Loss (ECL):{' '}
                  <strong>{formatMoney(riskSim.expectedCreditLoss)}</strong> • 99% Credit VaR:{' '}
                  <strong>{formatMoney(riskSim.creditVar99)}</strong> • RAROC: <strong>{riskSim.rarocPercent}%</strong>
                </div>
              </div>
            )}
            {mlIntel && (
              <div className="ai-box" style={{ marginBottom: '0.9rem' }}>
                <div style={{ display: 'flex', justifyContent: 'space-between', alignItems: 'center', flexWrap: 'wrap', gap: '0.5rem' }}>
                  <strong>ML Credit Intelligence &amp; Macro Stress Test</strong>
                  <div style={{ display: 'flex', gap: '0.4rem', alignItems: 'center' }}>
                    <span className="role-chip">{mlIntel.source}</span>
                    <span className={`fraud-pill ${mlIntel.anomaly?.isAnomaly ? 'HIGH_FRAUD_RISK' : 'CLEAR'}`}>
                      {mlIntel.anomaly?.isAnomaly ? 'ANOMALY_FLAGGED' : `GRADE_${mlIntel.mlCreditGrade}`}
                    </span>
                  </div>
                </div>
                <div style={{ marginTop: '0.5rem', fontSize: '0.86rem' }}>
                  ML PD: <strong>{mlIntel.mlProbabilityOfDefault}%</strong> • Decision: <strong>{mlIntel.recommendedDecision}</strong> • Model:{' '}
                  <strong>{mlIntel.modelVersion}</strong> (AUC {mlIntel.trainingAuc})
                </div>
                {mlIntel.anomaly?.reason && (
                  <div style={{ marginTop: '0.3rem', fontSize: '0.82rem', color: 'var(--muted)' }}>
                    <strong>Anomaly Check:</strong> {mlIntel.anomaly.reason}
                  </div>
                )}
                {Array.isArray(mlIntel.featureContributions) && mlIntel.featureContributions.length > 0 && (
                  <div style={{ marginTop: '0.55rem', display: 'flex', gap: '0.45rem', flexWrap: 'wrap' }}>
                    {mlIntel.featureContributions.slice(0, 4).map((f) => (
                      <span key={f.feature} className="role-chip">
                        {f.label}: {f.logOddsImpact >= 0 ? `+${f.logOddsImpact}` : f.logOddsImpact}
                      </span>
                    ))}
                  </div>
                )}
                {Array.isArray(mlIntel.stressTestScenarios) && mlIntel.stressTestScenarios.length > 0 && (
                  <div style={{ marginTop: '0.6rem', display: 'grid', gridTemplateColumns: 'repeat(auto-fit, minmax(180px, 1fr))', gap: '0.5rem' }}>
                    {mlIntel.stressTestScenarios.map((sc) => (
                      <div key={sc.scenario} style={{ padding: '0.45rem 0.6rem', border: '1px solid var(--border)', borderRadius: '6px', fontSize: '0.8rem' }}>
                        <div style={{ fontWeight: 600 }}>{sc.scenario}</div>
                        <div>Stressed PD: <strong>{sc.stressedPdPct}%</strong> ({sc.grade})</div>
                        <div>Expected Loss: <strong>{formatMoney(sc.expectedLossAmount)}</strong></div>
                      </div>
                    ))}
                  </div>
                )}
              </div>
            )}
            {rbiKfs && (
              <div className="ai-box" style={{ marginBottom: '0.9rem' }}>
                <div style={{ display: 'flex', justifyContent: 'space-between', alignItems: 'center', flexWrap: 'wrap', gap: '0.5rem' }}>
                  <strong>RBI Key Fact Statement (KFS) &amp; Indian Standards</strong>
                  <div style={{ display: 'flex', gap: '0.4rem', alignItems: 'center' }}>
                    <span className="role-chip">{rbiKfs.pslCategory}</span>
                    <span className={`fraud-pill ${rbiKfs.foirCompliant ? 'CLEAR' : 'HIGH_FRAUD_RISK'}`}>
                      {rbiKfs.foirCompliant ? `FOIR ${rbiKfs.foirPercent}% (<=50%)` : `FOIR ${rbiKfs.foirPercent}% (>50%)`}
                    </span>
                  </div>
                </div>
                <div style={{ marginTop: '0.5rem', fontSize: '0.85rem' }}>
                  <strong>{rbiKfs.cibilBand}</strong> • Principal: <strong>₹{Number(rbiKfs.principalInr).toLocaleString('en-IN')}</strong> • EMI:{' '}
                  <strong>₹{Number(rbiKfs.monthlyEmiInr).toLocaleString('en-IN')}/mo</strong> • Fee (1% + 18% GST):{' '}
                  <strong>₹{Number(rbiKfs.processingFeeInr).toLocaleString('en-IN')} + ₹{Number(rbiKfs.gstOnFeeInr).toLocaleString('en-IN')}</strong> • Net Disbursal:{' '}
                  <strong>₹{Number(rbiKfs.netDisbursalInr).toLocaleString('en-IN')}</strong>
                </div>
                <div style={{ marginTop: '0.35rem', fontSize: '0.8rem', color: 'var(--muted)' }}>
                  Cooling-Off Period: <strong>{rbiKfs.coolingOffDays} days</strong> • Nodal Officer: {rbiKfs.nodalGrievanceOfficer}
                </div>
              </div>
            )}
            {counterOffer && Array.isArray(counterOffer.options) && (
              <div className="ai-box" style={{ marginBottom: '0.9rem' }}>
                <div style={{ display: 'flex', justifyContent: 'space-between', alignItems: 'center', flexWrap: 'wrap', gap: '0.5rem' }}>
                  <strong>Smart Counter-Offer &amp; Eligibility Optimizer</strong>
                  <span className={`fraud-pill ${counterOffer.alreadyEligible ? 'CLEAR' : 'REVIEW_REQUIRED'}`}>
                    {counterOffer.alreadyEligible ? `ELIGIBLE (FOIR ${counterOffer.currentFoirPercent}%)` : `RESTRUCTURE ADVISED (${counterOffer.currentFoirPercent}%)`}
                  </span>
                </div>
                <div style={{ marginTop: '0.35rem', fontSize: '0.82rem', color: 'var(--muted)' }}>{counterOffer.summary}</div>
                <div style={{ marginTop: '0.6rem', display: 'grid', gridTemplateColumns: 'repeat(auto-fit, minmax(200px, 1fr))', gap: '0.5rem' }}>
                  {counterOffer.options.map((opt) => (
                    <div key={opt.optionType} style={{ padding: '0.55rem 0.65rem', border: '1px solid var(--border)', borderRadius: '6px', fontSize: '0.8rem' }}>
                      <div style={{ fontWeight: 600 }}>{opt.title}</div>
                      <div>Principal: <strong>{formatMoney(opt.suggestedAmountUsd)}</strong> • {opt.suggestedTermMonths}m</div>
                      <div>EMI: <strong>{formatMoney(opt.estimatedEmiUsd)}/mo</strong> • FOIR <strong>{opt.resultingFoirPercent}%</strong></div>
                      <button
                        type="button"
                        className="ghost small"
                        style={{ marginTop: '0.4rem' }}
                        onClick={() => {
                          setForm((f) => ({
                            ...f,
                            requestedAmount: String(Math.round(Number(opt.suggestedAmountUsd))),
                            termMonths: String(opt.suggestedTermMonths),
                          }));
                          setNotice(`Applied "${opt.title}" to your Credit Application form.`);
                        }}
                      >
                        Apply to Form
                      </button>
                    </div>
                  ))}
                </div>
              </div>
            )}
            {lifecycle && (
              <div className="ai-box" style={{ marginBottom: '0.9rem', borderColor: 'rgba(16, 185, 129, 0.35)' }}>
                <div style={{ display: 'flex', justifyContent: 'space-between', alignItems: 'center', flexWrap: 'wrap', gap: '0.5rem', marginBottom: '0.55rem' }}>
                  <strong>Loan Journey, Disbursement &amp; Compliance Lifecycle</strong>
                  <div style={{ display: 'flex', gap: '0.4rem', flexWrap: 'wrap' }}>
                    <span className="role-chip">Sanction: {lifecycle.sanctionStatus}</span>
                    <span className="role-chip">Disbursal: {lifecycle.disbursementStatus}</span>
                    <span className="role-chip">Account: {lifecycle.accountState}</span>
                    {lifecycle.slaBreached && <span className="fraud-pill HIGH_FRAUD_RISK">SLA BREACH (&gt;48h)</span>}
                    {(selectedLoan.status === 'APPROVED' || lifecycle.accountState === 'ACTIVE') && (
                      <button
                        type="button"
                        className="ghost small"
                        onClick={() => {
                          const lines = [
                            `INTELLICREDIT AI — SANCTION LETTER & ACCOUNT STATEMENT`,
                            `Loan Reference: #${selectedLoan.id} | Borrower: ${selectedLoan.applicantName} (${selectedLoan.applicantEmail})`,
                            `Sanctioned Principal: ${formatMoney(selectedLoan.requestedAmount)} | Tenure: ${selectedLoan.termMonths} months | APR: ${selectedLoan.recommendedApr}%`,
                            `Sanction Status: ${lifecycle.sanctionStatus} | e-Sign: ${lifecycle.applicantESignName || 'Pending'}`,
                            `Disbursement: ${lifecycle.disbursementStatus} (${lifecycle.maskedBankAccount || 'N/A'} / ${lifecycle.ifscCode || 'N/A'})`,
                            `Account State: ${lifecycle.accountState} | Outstanding: ${formatMoney(lifecycle.outstandingPrincipal)} | Total Paid: ${formatMoney(lifecycle.totalPaid)}`,
                            `e-Mandate: ${lifecycle.emandateRegistered ? lifecycle.emandateRef : 'Not Registered'}`,
                            `Generated: ${new Date().toISOString()}`,
                          ];
                          const blob = new Blob([lines.join('\n')], { type: 'text/plain;charset=utf-8;' });
                          const url = URL.createObjectURL(blob);
                          const a = document.createElement('a');
                          a.href = url;
                          a.download = `intellicredit-sanction-statement-${selectedLoan.id}.txt`;
                          a.click();
                          URL.revokeObjectURL(url);
                        }}
                      >
                        Download Sanction &amp; Statement
                      </button>
                    )}
                  </div>
                </div>

                {selectedLoan.status === 'APPROVED' && lifecycle.sanctionStatus === 'OFFERED' && !isStaff && (
                  <div style={{ padding: '0.6rem', border: '1px solid var(--border)', borderRadius: '8px', marginBottom: '0.6rem' }}>
                    <div style={{ fontWeight: 600, fontSize: '0.84rem', marginBottom: '0.35rem' }}>
                      Sanction Offer Ready — Accept KFS &amp; e-Sign (Expires {lifecycle.sanctionExpiresAt ? new Date(lifecycle.sanctionExpiresAt).toLocaleDateString() : '14d'})
                    </div>
                    <div className="otp-inline-row">
                      <input value={eSignName} onChange={(e) => setESignName(e.target.value)} placeholder="Type Full Name to e-Sign" />
                      <label style={{ margin: 0, display: 'flex', alignItems: 'center', gap: '0.25rem', fontSize: '0.78rem' }}>
                        <input type="checkbox" checked={kfsAcceptedBox} onChange={(e) => setKfsAcceptedBox(e.target.checked)} style={{ width: 'auto' }} /> Accept RBI KFS
                      </label>
                      <button
                        type="button"
                        className="gold small"
                        onClick={async () => {
                          try {
                            const updated = await api.acceptSanction(selectedLoan.id, { eSignName, kfsAccepted: kfsAcceptedBox }, auth.token);
                            setLifecycle(updated);
                            setNotice('Sanction Letter & RBI KFS accepted via e-Sign.');
                          } catch (err) { setError(err.message); }
                        }}
                      >
                        Accept &amp; e-Sign
                      </button>
                    </div>
                  </div>
                )}

                {isStaff && selectedLoan.status === 'APPROVED' && lifecycle.sanctionStatus === 'ACCEPTED' && lifecycle.disbursementStatus !== 'DISBURSED' && (
                  <div style={{ padding: '0.6rem', border: '1px solid var(--border)', borderRadius: '8px', marginBottom: '0.6rem' }}>
                    <div style={{ fontWeight: 600, fontSize: '0.84rem', marginBottom: '0.35rem' }}>Maker-Checker Disbursement Control</div>
                    {lifecycle.disbursementStatus === 'PENDING' ? (
                      <div className="otp-inline-row">
                        <input value={disbForm.bankAccount} onChange={(e) => setDisbForm({ ...disbForm, bankAccount: e.target.value })} placeholder="Verified Bank A/C" />
                        <input value={disbForm.ifscCode} onChange={(e) => setDisbForm({ ...disbForm, ifscCode: e.target.value.toUpperCase() })} placeholder="IFSC Code" />
                        <button
                          type="button"
                          className="secondary small"
                          onClick={async () => {
                            try {
                              const updated = await api.initiateDisbursement(selectedLoan.id, disbForm, auth.token);
                              setLifecycle(updated);
                              setNotice('Disbursement initiated by Maker. Awaiting Checker approval.');
                            } catch (err) { setError(err.message); }
                          }}
                        >
                          Maker: Initiate Payout
                        </button>
                      </div>
                    ) : (
                      <div style={{ display: 'flex', justifyContent: 'space-between', alignItems: 'center', flexWrap: 'wrap', gap: '0.5rem', fontSize: '0.82rem' }}>
                        <span>Initiated by <strong>{lifecycle.disbursementMakerEmail}</strong> to {lifecycle.maskedBankAccount} ({lifecycle.ifscCode})</span>
                        {canDecide && (
                          <button
                            type="button"
                            className="success small"
                            onClick={async () => {
                              try {
                                const updated = await api.approveDisbursement(selectedLoan.id, auth.token);
                                setLifecycle(updated);
                                setNotice('Checker approved direct disbursement! Loan account is now ACTIVE.');
                              } catch (err) { setError(err.message); }
                            }}
                          >
                            Checker: Approve &amp; Disburse
                          </button>
                        )}
                      </div>
                    )}
                  </div>
                )}

                {lifecycle.accountState === 'ACTIVE' && (
                  <div style={{ padding: '0.6rem', border: '1px solid var(--border)', borderRadius: '8px', marginBottom: '0.6rem' }}>
                    <div style={{ display: 'flex', justifyContent: 'space-between', flexWrap: 'wrap', gap: '0.5rem', fontSize: '0.83rem', marginBottom: '0.45rem' }}>
                      <span>Outstanding: <strong>{formatMoney(lifecycle.outstandingPrincipal)}</strong> • Total Paid: <strong>{formatMoney(lifecycle.totalPaid)}</strong></span>
                      <span>e-Mandate: <strong>{lifecycle.emandateRegistered ? lifecycle.emandateRef : 'Not Registered'}</strong></span>
                    </div>
                    <div className="otp-inline-row">
                      {!lifecycle.emandateRegistered && (
                        <button
                          type="button"
                          className="secondary small"
                          onClick={async () => {
                            try {
                              setLifecycle(await api.registerEmandate(selectedLoan.id, auth.token));
                              setNotice('e-NACH auto-debit mandate registered.');
                            } catch (err) { setError(err.message); }
                          }}
                        >
                          Register e-Mandate
                        </button>
                      )}
                      <input type="number" value={payForm.amount} onChange={(e) => setPayForm({ ...payForm, amount: e.target.value })} placeholder="Amount" />
                      <select value={payForm.paymentType} onChange={(e) => setPayForm({ ...payForm, paymentType: e.target.value })}>
                        <option value="EMI">Regular EMI</option>
                        <option value="PART_PAYMENT">Part-Payment</option>
                        <option value="FORECLOSURE">Full Foreclosure</option>
                      </select>
                      <button
                        type="button"
                        className="gold small"
                        onClick={async () => {
                          try {
                            setLifecycle(await api.recordPayment(selectedLoan.id, { amount: Number(payForm.amount), paymentType: payForm.paymentType }, auth.token));
                            setNotice(`${payForm.paymentType} payment recorded.`);
                          } catch (err) { setError(err.message); }
                        }}
                      >
                        Pay Now
                      </button>
                      {!isStaff && (
                        <button
                          type="button"
                          className="ghost small"
                          onClick={async () => {
                            try {
                              setLifecycle(await api.exitCoolingOff(selectedLoan.id, 1, auth.token));
                              setNotice('Exited under RBI Cooling-Off rule with proportionate APR and zero penalty.');
                            } catch (err) { setError(err.message); }
                          }}
                        >
                          RBI Cooling-Off Exit
                        </button>
                      )}
                    </div>
                  </div>
                )}

                <div className="grid-2">
                  <div style={{ fontSize: '0.8rem' }}>
                    <strong>Co-Applicants / Guarantors ({(lifecycle.coApplicants || []).length})</strong>
                    <div className="otp-inline-row" style={{ marginTop: '0.3rem' }}>
                      <input placeholder="Name" value={coAppForm.fullName} onChange={(e) => setCoAppForm({ ...coAppForm, fullName: e.target.value })} />
                      <select value={coAppForm.relation} onChange={(e) => setCoAppForm({ ...coAppForm, relation: e.target.value })}>
                        <option value="CO_APPLICANT">Co-Applicant</option>
                        <option value="GUARANTOR">Guarantor</option>
                      </select>
                      <button
                        type="button"
                        className="ghost small"
                        onClick={async () => {
                          try {
                            setLifecycle(await api.addCoApplicant(selectedLoan.id, coAppForm, auth.token));
                            setCoAppForm({ ...coAppForm, fullName: '' });
                            setNotice('Co-applicant / Guarantor added with consent.');
                          } catch (err) { setError(err.message); }
                        }}
                      >
                        + Add
                      </button>
                    </div>
                  </div>
                  {isStaff && (
                    <div style={{ fontSize: '0.8rem' }}>
                      <strong>KYC/AML ({lifecycle.kycAmlStatus}) &amp; Collections ({lifecycle.collectionBucket})</strong>
                      <div className="otp-inline-row" style={{ marginTop: '0.3rem' }}>
                        <button
                          type="button"
                          className="ghost small"
                          onClick={async () => {
                            try {
                              setLifecycle(await api.screenKycAml(selectedLoan.id, { pan: 'ABCDE1234F', videoKycCompleted: true, pepOrSanctionHit: false }, auth.token));
                              setNotice('PAN, Video KYC & Sanctions screening completed.');
                            } catch (err) { setError(err.message); }
                          }}
                        >
                          Run KYC/AML
                        </button>
                        <button
                          type="button"
                          className="ghost small"
                          onClick={async () => {
                            try {
                              setLifecycle(await api.runDocForensics(selectedLoan.id, { documentName: 'Uploaded Statement', contentText: selectedLoan.aiExtractedData || form.documentText, passwordProtected: true }, auth.token));
                              setNotice('Document OCR, SHA-256 duplicate & tamper check completed.');
                            } catch (err) { setError(err.message); }
                          }}
                        >
                          Doc Forensics
                        </button>
                        <input type="number" min="0" style={{ width: '70px' }} value={dpdForm.daysPastDue} onChange={(e) => setDpdForm({ ...dpdForm, daysPastDue: Number(e.target.value) })} />
                        <button
                          type="button"
                          className="ghost small"
                          onClick={async () => {
                            try {
                              setLifecycle(await api.updateCollections(selectedLoan.id, dpdForm, auth.token));
                              setNotice('Collections SMA/NPA bucket updated.');
                            } catch (err) { setError(err.message); }
                          }}
                        >
                          Update DPD
                        </button>
                      </div>
                    </div>
                  )}
                </div>

                {canDecide && (
                  <div style={{ marginTop: '0.6rem', paddingTop: '0.5rem', borderTop: '1px solid var(--border)', fontSize: '0.8rem' }}>
                    <strong>Credit Committee Voting ({(lifecycle.committeeVotes || []).length} votes recorded)</strong>
                    <div className="otp-inline-row" style={{ marginTop: '0.3rem' }}>
                      <select value={committeeForm.vote} onChange={(e) => setCommitteeForm({ ...committeeForm, vote: e.target.value })}>
                        <option value="APPROVE">Committee: APPROVE</option>
                        <option value="REJECT">Committee: REJECT</option>
                        <option value="DEFER">Committee: DEFER</option>
                      </select>
                      <input placeholder="Committee vote rationale..." value={committeeForm.rationale} onChange={(e) => setCommitteeForm({ ...committeeForm, rationale: e.target.value })} />
                      <button
                        type="button"
                        className="secondary small"
                        onClick={async () => {
                          try {
                            setLifecycle(await api.committeeVote(selectedLoan.id, committeeForm, auth.token));
                            setCommitteeForm({ ...committeeForm, rationale: '' });
                            setNotice('Credit Committee vote recorded.');
                          } catch (err) { setError(err.message); }
                        }}
                      >
                        Cast Vote
                      </button>
                    </div>
                  </div>
                )}
              </div>
            )}
            <div className="ai-box" style={{ marginBottom: '0.9rem' }}>
              <div style={{ display: 'flex', justifyContent: 'space-between', alignItems: 'center', flexWrap: 'wrap', gap: '0.5rem', marginBottom: '0.55rem' }}>
                <strong>AI Intelligence Lab (Dossier Tools)</strong>
                <div style={{ display: 'flex', gap: '0.4rem', flexWrap: 'wrap' }}>
                  <button type="button" className="ghost small" onClick={async () => { try { setPathApproval(await api.getPathToApproval(selectedLoan.id, auth.token)); } catch (err) { setError(err.message); } }}>
                    Path to Approval
                  </button>
                  {isStaff && (
                    <>
                      <button type="button" className="ghost small" onClick={async () => { try { setDevilsAdvocate(await api.getDevilsAdvocate(selectedLoan.id, 'APPROVED', auth.token)); } catch (err) { setError(err.message); } }}>
                        Devil&apos;s Advocate (Approve)
                      </button>
                      <button type="button" className="ghost small" onClick={async () => { try { setDevilsAdvocate(await api.getDevilsAdvocate(selectedLoan.id, 'REJECTED', auth.token)); } catch (err) { setError(err.message); } }}>
                        Devil&apos;s Advocate (Decline)
                      </button>
                      <button type="button" className="ghost small" onClick={async () => { try { const ev = await api.getEvidenceMemo(selectedLoan.id, auth.token); setEvidenceMemo(ev); setSelectedEvidence(ev[0] || null); } catch (err) { setError(err.message); } }}>
                        Evidence-Linked CAM
                      </button>
                      <button type="button" className="ghost small" onClick={async () => { try { setMoneyTrail(await api.analyzeMoneyTrail(selectedLoan.id, {}, auth.token)); } catch (err) { setError(err.message); } }}>
                        Money Trail Graph
                      </button>
                    </>
                  )}
                </div>
              </div>

              {pathApproval && (
                <div style={{ padding: '0.55rem', border: '1px solid var(--border)', borderRadius: '8px', marginBottom: '0.55rem' }}>
                  <div style={{ fontWeight: 600, fontSize: '0.83rem', marginBottom: '0.3rem' }}>
                    Path to Approval — {pathApproval.completionPct}% Ready
                  </div>
                  <div style={{ height: '7px', borderRadius: '999px', background: 'rgba(148,163,184,0.2)', overflow: 'hidden', marginBottom: '0.45rem' }}>
                    <div style={{ width: `${pathApproval.completionPct}%`, height: '100%', background: 'var(--emerald)' }} />
                  </div>
                  {(pathApproval.steps || []).map((st) => (
                    <div key={st.stepId} style={{ fontSize: '0.79rem', color: st.completed ? 'var(--emerald)' : 'var(--muted)' }}>
                      {st.completed ? '✓' : '○'} {st.title} ({st.targetMetric})
                    </div>
                  ))}
                </div>
              )}

              {devilsAdvocate && (
                <div style={{ padding: '0.55rem', border: '1px solid rgba(212,168,83,0.45)', borderRadius: '8px', marginBottom: '0.55rem' }}>
                  <div style={{ fontWeight: 600, fontSize: '0.83rem', marginBottom: '0.35rem' }}>
                    Devil&apos;s Advocate Underwriter ({devilsAdvocate.stance})
                  </div>
                  {(devilsAdvocate.arguments || []).map((arg, i) => (
                    <div key={i} style={{ fontSize: '0.79rem', marginBottom: '0.3rem' }}>
                      <strong>{arg.point}:</strong> {arg.evidence} <span className="role-chip">{arg.sourceRef}</span>
                    </div>
                  ))}
                </div>
              )}

              {Array.isArray(evidenceMemo) && (
                <div style={{ padding: '0.55rem', border: '1px solid var(--border)', borderRadius: '8px', marginBottom: '0.55rem' }}>
                  <div style={{ fontWeight: 600, fontSize: '0.83rem', marginBottom: '0.35rem' }}>
                    Evidence-Linked Credit Memo (click any sentence to inspect source)
                  </div>
                  <div style={{ display: 'grid', gap: '0.3rem' }}>
                    {evidenceMemo.map((s) => (
                      <button
                        key={s.id}
                        type="button"
                        className="ghost small"
                        style={{
                          textAlign: 'left',
                          justifyContent: 'flex-start',
                          borderColor: s.supported ? 'var(--border)' : 'rgba(239,68,68,0.65)',
                          background: s.supported ? 'transparent' : 'rgba(239,68,68,0.10)',
                        }}
                        onClick={() => setSelectedEvidence(s)}
                      >
                        {s.supported ? '✓' : '⚠ UNSUPPORTED:'} {s.sentence}
                      </button>
                    ))}
                  </div>
                  {selectedEvidence && (
                    <div className="preview-bar" style={{ marginTop: '0.45rem', fontSize: '0.79rem' }}>
                      <strong>{selectedEvidence.evidenceType}:</strong> {selectedEvidence.evidenceDetail}
                    </div>
                  )}
                </div>
              )}

              {moneyTrail && (
                <div style={{ padding: '0.55rem', border: '1px solid var(--border)', borderRadius: '8px', marginBottom: '0.55rem', fontSize: '0.8rem' }}>
                  <div style={{ display: 'flex', justifyContent: 'space-between', alignItems: 'center', marginBottom: '0.35rem' }}>
                    <strong>Money Trail Graph &amp; Circular Trading Check</strong>
                    <span className={`fraud-pill ${moneyTrail.circularTradingDetected ? 'HIGH_FRAUD_RISK' : 'CLEAR'}`}>
                      {moneyTrail.circularTradingDetected ? 'CIRCULAR CYCLE FLAGGED' : 'CLEAN TRAIL'}
                    </span>
                  </div>
                  <div style={{ color: 'var(--muted)', marginBottom: '0.35rem' }}>{moneyTrail.verdict} (Round-Trip: {formatMoney(moneyTrail.suspiciousRoundTripAmount)})</div>
                  <div style={{ display: 'flex', gap: '0.4rem', flexWrap: 'wrap' }}>
                    {(moneyTrail.transfers || []).map((t, i) => (
                      <span key={i} className="role-chip">{t.from} → {t.to} ({formatMoney(t.amount)})</span>
                    ))}
                  </div>
                </div>
              )}

              <div style={{ padding: '0.55rem', border: '1px solid var(--border)', borderRadius: '8px' }}>
                <div style={{ fontWeight: 600, fontSize: '0.83rem', marginBottom: '0.35rem' }}>
                  Voice Loan Guide (Grounded KFS Explainer — English, हिन्दी, ಕನ್ನಡ)
                </div>
                <div className="otp-inline-row">
                  <select value={voiceLang} onChange={(e) => setVoiceLang(e.target.value)} style={{ maxWidth: '130px' }}>
                    <option value="en">English</option>
                    <option value="hi">हिन्दी (Hindi)</option>
                    <option value="kn">ಕನ್ನಡ (Kannada)</option>
                  </select>
                  <input value={voiceQuestion} onChange={(e) => setVoiceQuestion(e.target.value)} placeholder="Ask about KFS fees, GST, rate, or cooling-off..." />
                  <button
                    type="button"
                    className="gold small"
                    onClick={async () => {
                      try {
                        const res = await api.askVoiceGuide(selectedLoan.id, { language: voiceLang, question: voiceQuestion }, auth.token);
                        setVoiceGuideRes(res);
                        if (typeof window !== 'undefined' && window.speechSynthesis) {
                          window.speechSynthesis.cancel();
                          const utter = new SpeechSynthesisUtterance(voiceQuestion.trim() ? res.groundedAnswer : res.kfsVoiceSummary);
                          utter.lang = res.speechLangCode || 'en-IN';
                          window.speechSynthesis.speak(utter);
                        }
                      } catch (err) { setError(err.message); }
                    }}
                  >
                    ▶ Explain &amp; Speak
                  </button>
                </div>
                {voiceGuideRes && (
                  <div style={{ marginTop: '0.45rem', fontSize: '0.81rem', color: 'var(--muted)' }}>
                    <div><strong>KFS Summary:</strong> {voiceGuideRes.kfsVoiceSummary}</div>
                    {voiceQuestion.trim() && <div style={{ marginTop: '0.25rem', color: 'var(--text)' }}><strong>Grounded Answer:</strong> {voiceGuideRes.groundedAnswer}</div>}
                  </div>
                )}
              </div>
            </div>

            {selectedLoan.aiSummary && (
              <div className="ai-box">
                <strong>Executive Underwriting Brief:</strong>
                <p style={{ margin: '0.35rem 0 0.75rem' }}>{selectedLoan.aiSummary}</p>
                <strong>Extracted Financial Profile:</strong> {selectedLoan.aiExtractedData}
              </div>
            )}
            <h3 style={{ fontSize: '0.95rem', marginTop: '1.1rem', marginBottom: '0.4rem' }}>Compliance &amp; Activity Ledger</h3>
            <ul className="audit-list">
              {auditLogs.map((log) => (
                <li key={log.id} className="audit-item">
                  <strong>{log.action}</strong> by {log.actorEmail} — {log.details}
                </li>
              ))}
            </ul>
            <div style={{ marginTop: '1.25rem', borderTop: '1px solid var(--border)', paddingTop: '1rem' }}>
              <div style={{ display: 'flex', justifyContent: 'space-between', alignItems: 'center', marginBottom: '0.5rem' }}>
                <h3 style={{ margin: 0, fontSize: '1rem' }}>ML Model Monitoring &amp; Drift Control</h3>
                <button
                  type="button"
                  className="ghost small"
                  onClick={() => api.getModelMonitoring(auth.token).then(setModelMonitoring).catch(() => {})}
                >
                  Load Model Telemetry
                </button>
              </div>
              {modelMonitoring && (
                <div className="kpi-grid">
                  <div className="kpi-card"><div className="kpi-label">Logged Decisions</div><div className="kpi-value">{modelMonitoring.totalDecisionsLogged}</div></div>
                  <div className="kpi-card"><div className="kpi-label">Approval Rate</div><div className="kpi-value">{modelMonitoring.approvalRatePct}%</div></div>
                  <div className="kpi-card"><div className="kpi-label">Avg Predicted PD</div><div className="kpi-value">{modelMonitoring.averagePredictedPdPct}%</div></div>
                  <div className="kpi-card"><div className="kpi-label">Drift Status</div><div className="kpi-value" style={{ fontSize: '0.9rem' }}>{modelMonitoring.driftStatus}</div></div>
                </div>
              )}
            </div>
          </section>
        )}

        {activeTab === 'analytics' && isStaff && (
          <section className="card">
            <div className="card-header">
              <h2>
                <span className="live-dot" style={{ background: sseConnected ? '#10b981' : '#6b7280' }} />
                Live Desk Activity
              </h2>
              <span style={{ fontSize: '0.8rem', color: 'var(--muted)' }}>
                {sseConnected ? 'Live Sync Active' : 'Connecting...'}
              </span>
            </div>
            <div className="event-feed">
              {liveEvents.map((ev, idx) => (
                <div key={idx} className="event-row">
                  <span>
                    <strong>{ev.eventType}</strong> (Ref #{ev.loanId}) — {ev.message}
                  </span>
                  <span style={{ color: 'var(--muted)', whiteSpace: 'nowrap' }}>{ev.status}</span>
                </div>
              ))}
              {liveEvents.length === 0 && (
                <div style={{ fontSize: '0.85rem', color: 'var(--muted)' }}>
                  Monitoring live applications, document verifications, and risk alerts...
                </div>
              )}
            </div>
            <div style={{ marginTop: '1.25rem', borderTop: '1px solid var(--border)', paddingTop: '1rem' }}>
              <div style={{ display: 'flex', justifyContent: 'space-between', alignItems: 'center', marginBottom: '0.5rem' }}>
                <h3 style={{ margin: 0, fontSize: '1rem' }}>ML Model Monitoring &amp; Drift Control</h3>
                <button
                  type="button"
                  className="ghost small"
                  onClick={() => api.getModelMonitoring(auth.token).then(setModelMonitoring).catch(() => {})}
                >
                  Load Model Telemetry
                </button>
              </div>
              {modelMonitoring && (
                <div className="kpi-grid">
                  <div className="kpi-card"><div className="kpi-label">Logged Decisions</div><div className="kpi-value">{modelMonitoring.totalDecisionsLogged}</div></div>
                  <div className="kpi-card"><div className="kpi-label">Approval Rate</div><div className="kpi-value">{modelMonitoring.approvalRatePct}%</div></div>
                  <div className="kpi-card"><div className="kpi-label">Avg Predicted PD</div><div className="kpi-value">{modelMonitoring.averagePredictedPdPct}%</div></div>
                  <div className="kpi-card"><div className="kpi-label">Drift Status</div><div className="kpi-value" style={{ fontSize: '0.9rem' }}>{modelMonitoring.driftStatus}</div></div>
                </div>
              )}
            </div>
          </section>
        )}

        {activeTab === 'admin' && isAdmin && (
          <section className="card">
            <div className="card-header">
              <h2>Team &amp; Access Control</h2>
              {telemetry && (
                <button
                  type="button"
                  className="ghost small"
                  onClick={() => api.getTelemetry(auth.token).then(setTelemetry).catch(() => {})}
                >
                  Refresh Telemetry
                </button>
              )}
            </div>
            {telemetry && (
              <div className="kpi-grid" style={{ marginBottom: '1rem' }}>
                <div className="kpi-card">
                  <div className="kpi-label">Risk Microservice</div>
                  <div className="kpi-value" style={{ fontSize: '1.05rem' }}>{telemetry.riskServiceStatus}</div>
                </div>
                <div className="kpi-card">
                  <div className="kpi-label">JVM Heap</div>
                  <div className="kpi-value" style={{ fontSize: '1.05rem' }}>{telemetry.jvmUsedMemoryMb} / {telemetry.jvmMaxMemoryMb} MB</div>
                </div>
                <div className="kpi-card">
                  <div className="kpi-label">Uptime</div>
                  <div className="kpi-value" style={{ fontSize: '1.05rem' }}>{telemetry.uptimeSeconds}s</div>
                </div>
                <div className="kpi-card">
                  <div className="kpi-label">Java Runtime</div>
                  <div className="kpi-value" style={{ fontSize: '1.05rem' }}>{telemetry.javaVersion}</div>
                </div>
                <div className="kpi-card">
                  <div className="kpi-label">Metrics (C/A/F)</div>
                  <div className="kpi-value" style={{ fontSize: '1.05rem' }}>
                    {telemetry.loansCreatedMetric}/{telemetry.loansApprovedMetric}/{telemetry.fraudAlertsMetric}
                  </div>
                </div>
              </div>
            )}
            <form onSubmit={handleCreateStaff} style={{ marginBottom: '1rem' }}>
              <div className="form-row-2">
                <input placeholder="Full Name" value={staffForm.fullName} onChange={(e) => setStaffForm({ ...staffForm, fullName: e.target.value })} required />
                <input type="email" placeholder="Work Email" value={staffForm.email} onChange={(e) => setStaffForm({ ...staffForm, email: e.target.value })} required />
              </div>
              <div className="form-row-2" style={{ marginTop: '0.5rem' }}>
                <input placeholder="Phone Number" value={staffForm.phoneNumber} onChange={(e) => setStaffForm({ ...staffForm, phoneNumber: e.target.value })} />
                <input placeholder="Branch / City" value={staffForm.city} onChange={(e) => setStaffForm({ ...staffForm, city: e.target.value })} />
              </div>
              <div className="form-row-2" style={{ marginTop: '0.5rem' }}>
                <input placeholder="Employee ID (e.g. EMP-LO-101)" value={staffForm.employeeId} onChange={(e) => setStaffForm({ ...staffForm, employeeId: e.target.value.toUpperCase() })} />
                <select value={staffForm.role} onChange={(e) => setStaffForm({ ...staffForm, role: e.target.value })}>
                  <option value="LOAN_OFFICER">LOAN_OFFICER</option>
                  <option value="UNDERWRITER">UNDERWRITER</option>
                </select>
              </div>
              <div className="form-row-2" style={{ marginTop: '0.5rem' }}>
                <input type="password" placeholder="Temporary Password (min 8 chars)" value={staffForm.password} onChange={(e) => setStaffForm({ ...staffForm, password: e.target.value })} required minLength={8} />
                <button type="submit" className="small">Provision Team Member &amp; Email Credentials</button>
              </div>
            </form>
            <div className="table-wrap">
              <table>
                <thead>
                  <tr><th>ID</th><th>Emp ID</th><th>Name</th><th>Email</th><th>City / Phone</th><th>Role</th><th>Status</th><th>Action</th></tr>
                </thead>
                <tbody>
                  {users.map((u) => (
                    <tr key={u.id}>
                      <td>#{u.id}</td>
                      <td>{u.employeeId || '—'}</td>
                      <td>{u.fullName}</td>
                      <td>{u.email}</td>
                      <td>{[u.city, u.phoneNumber].filter(Boolean).join(' • ') || '—'}</td>
                      <td><span className="badge">{u.role}</span></td>
                      <td><span className={`fraud-pill ${u.approvalStatus === 'PENDING_APPROVAL' || u.approvalStatus === 'REACTIVATION_REQUESTED' ? 'REVIEW_REQUIRED' : u.approvalStatus === 'REJECTED' ? 'HIGH_FRAUD_RISK' : 'CLEAR'}`}>{u.approvalStatus || 'APPROVED'}</span></td>
                      <td>
                        {u.role !== 'ADMIN' ? (
                          <button
                            type="button"
                            className="danger small"
                            onClick={async () => {
                              try {
                                await api.removeUserProfile(u.id, auth.token);
                                setNotice(`Removed profile for ${u.fullName} (${u.email}).`);
                                await loadLoans();
                              } catch (err) {
                                setError(err.message);
                              }
                            }}
                          >
                            Remove
                          </button>
                        ) : (
                          <span style={{ fontSize: '0.78rem', color: 'var(--muted)' }}>Sole Admin</span>
                        )}
                      </td>
                    </tr>
                  ))}
                </tbody>
              </table>
            </div>
            {pendingStaff.length > 0 && (
              <div style={{ marginTop: '1.25rem', borderTop: '1px solid var(--border)', paddingTop: '1rem' }}>
                <h3 style={{ marginTop: 0, fontSize: '1rem' }}>Pending Staff Approvals &amp; Reactivation Requests ({pendingStaff.length})</h3>
                <div className="event-feed">
                  {pendingStaff.map((st) => (
                    <div key={st.id} className="event-row" style={{ alignItems: 'center' }}>
                      <span>
                        <strong>{st.fullName}</strong> ({st.role}) — {st.email} {st.employeeId ? `• ${st.employeeId}` : ''} {st.city ? `• ${st.city}` : ''}
                      </span>
                      <div style={{ display: 'flex', gap: '0.4rem' }}>
                        <button
                          type="button"
                          className="success small"
                          onClick={async () => {
                            await api.approveStaff(st.id, auth.token);
                            setNotice(`Approved ${st.fullName} as ${st.role}.`);
                            await loadLoans();
                          }}
                        >
                          Approve
                        </button>
                        <button
                          type="button"
                          className="danger small"
                          onClick={async () => {
                            await api.rejectStaff(st.id, auth.token);
                            setNotice(`Declined ${st.fullName}'s staff request.`);
                            await loadLoans();
                          }}
                        >
                          Decline
                        </button>
                      </div>
                    </div>
                  ))}
                </div>
              </div>
            )}
            <div style={{ marginTop: '1.25rem', borderTop: '1px solid var(--border)', paddingTop: '1rem' }}>
              <div style={{ display: 'flex', justifyContent: 'space-between', alignItems: 'center', marginBottom: '0.5rem' }}>
                <h3 style={{ margin: 0, fontSize: '1rem' }}>ML Model Monitoring &amp; Drift Control</h3>
                <button
                  type="button"
                  className="ghost small"
                  onClick={() => api.getModelMonitoring(auth.token).then(setModelMonitoring).catch(() => {})}
                >
                  Load Model Telemetry
                </button>
              </div>
              {modelMonitoring && (
                <div className="kpi-grid">
                  <div className="kpi-card"><div className="kpi-label">Logged Decisions</div><div className="kpi-value">{modelMonitoring.totalDecisionsLogged}</div></div>
                  <div className="kpi-card"><div className="kpi-label">Approval Rate</div><div className="kpi-value">{modelMonitoring.approvalRatePct}%</div></div>
                  <div className="kpi-card"><div className="kpi-label">Avg Predicted PD</div><div className="kpi-value">{modelMonitoring.averagePredictedPdPct}%</div></div>
                  <div className="kpi-card"><div className="kpi-label">Drift Status</div><div className="kpi-value" style={{ fontSize: '0.9rem' }}>{modelMonitoring.driftStatus}</div></div>
                </div>
              )}
            </div>
          </section>
        )}

        {activeTab === 'aihub' && (
          <div style={{ display: 'grid', gap: '1.25rem' }}>
            {marketRates && (
              <section className="kpi-grid">
                <div className="kpi-card">
                  <div className="kpi-label">Live USD / INR</div>
                  <div className="kpi-value">₹{marketRates.usdToInr}</div>
                </div>
                <div className="kpi-card">
                  <div className="kpi-label">RBI Repo Rate</div>
                  <div className="kpi-value">{marketRates.rbiRepoRatePct}%</div>
                </div>
                <div className="kpi-card">
                  <div className="kpi-label">Prime Benchmark APR</div>
                  <div className="kpi-value">{marketRates.primeBenchmarkAprPct}%</div>
                </div>
                <div className="kpi-card">
                  <div className="kpi-label">FX Feed Source</div>
                  <div className="kpi-value" style={{ fontSize: '0.95rem' }}>{marketRates.fxSource}</div>
                </div>
              </section>
            )}

            <div className="grid-2">
              <section className="card">
                <h2 style={{ marginTop: 0 }}>AI Credit Readiness Coach (ML)</h2>
                <p style={{ fontSize: '0.84rem', color: 'var(--muted)' }}>
                  Simulate how boosting your credit score or lowering monthly obligations cuts your default risk &amp; APR.
                </p>
                <div className="form-row-2">
                  <div>
                    <label>Score Boost (+{coachInput.scoreBoost} pts)</label>
                    <input type="range" min="10" max="150" step="5" value={coachInput.scoreBoost} onChange={(e) => setCoachInput({ ...coachInput, scoreBoost: Number(e.target.value) })} />
                  </div>
                  <div>
                    <label>DTI Reduction (-{coachInput.dtiReductionPct}%)</label>
                    <input type="range" min="2" max="30" step="2" value={coachInput.dtiReductionPct} onChange={(e) => setCoachInput({ ...coachInput, dtiReductionPct: Number(e.target.value) })} />
                  </div>
                </div>
                <label>Income Growth (+{coachInput.incomeGrowthPct}%)</label>
                <input type="range" min="0" max="50" step="5" value={coachInput.incomeGrowthPct} onChange={(e) => setCoachInput({ ...coachInput, incomeGrowthPct: Number(e.target.value) })} />
                <div className="btn-row">
                  <button
                    type="button"
                    className="gold"
                    disabled={coachBusy}
                    onClick={async () => {
                      setCoachBusy(true);
                      try {
                        const res = await api.runCreditCoach({
                          amount: Number(form.requestedAmount),
                          tenureMonths: Number(form.termMonths),
                          annualIncome: Number(form.annualIncome),
                          creditScore: Number(form.creditScore),
                          debtToIncomeRatio: Number(loanValidation.estDti.toFixed(1)) || 22,
                          loanType: 'SME',
                          ...coachInput,
                        }, auth.token);
                        setCoachResult(res);
                      } catch (err) {
                        setError(err.message);
                      } finally {
                        setCoachBusy(false);
                      }
                    }}
                  >
                    {coachBusy ? 'Running ML Coach...' : 'Run ML Credit Coach'}
                  </button>
                </div>
                {coachResult && (
                  <div className="ai-box" style={{ marginTop: '0.85rem' }}>
                    <div style={{ display: 'flex', justifyContent: 'space-between', alignItems: 'center' }}>
                      <strong>{coachResult.source}</strong>
                      <span className="fraud-pill CLEAR">-{coachResult.pdImprovementPct}% PD Drop</span>
                    </div>
                    <div style={{ marginTop: '0.45rem' }}>
                      Current PD: <strong>{coachResult.currentPdPct}% ({coachResult.currentGrade})</strong> → Optimized:{' '}
                      <strong>{coachResult.optimizedPdPct}% ({coachResult.optimizedGrade})</strong> • Est. APR Savings:{' '}
                      <strong>{coachResult.estimatedAprSavingsPct}%</strong>
                    </div>
                    <ul style={{ margin: '0.5rem 0 0', paddingLeft: '1.1rem', fontSize: '0.82rem' }}>
                      {(coachResult.actionPlan || []).map((tip, i) => <li key={i}>{tip}</li>)}
                    </ul>
                  </div>
                )}
              </section>

              <section className="card">
                <h2 style={{ marginTop: 0 }}>AI Financial Statement Scanner</h2>
                <p style={{ fontSize: '0.84rem', color: 'var(--muted)' }}>
                  Scan salary slips, bank summaries, or balance notes for underwriting readiness before submitting.
                </p>
                <textarea rows="4" value={statementInput} onChange={(e) => setStatementInput(e.target.value)} />
                <div className="btn-row">
                  <button
                    type="button"
                    className="secondary"
                    onClick={async () => {
                      try {
                        const res = await api.analyzeStatement(statementInput, auth.token);
                        setStatementResult(res);
                      } catch (err) {
                        setError(err.message);
                      }
                    }}
                  >
                    Scan Statement with AI
                  </button>
                </div>
                {statementResult && (
                  <div className="ai-box" style={{ marginTop: '0.85rem' }}>
                    <div><strong>Readiness Score:</strong> {statementResult.readinessScore}/100 ({statementResult.verdict})</div>
                    <div><strong>Detected Peak Figure:</strong> {formatMoney(statementResult.detectedPeakFigure)}</div>
                    <div style={{ marginTop: '0.35rem', fontSize: '0.82rem', color: 'var(--muted)' }}>{statementResult.aiSummary}</div>
                  </div>
                )}
              </section>
            </div>

            <section className="card">
              <h2 style={{ marginTop: 0 }}>Instant Indian KYC (PAN &amp; Aadhaar Verhoeff) + RBI KFS Preview</h2>
              <div className="form-row-2">
                <div>
                  <label>PAN Number (10-char e.g. ABCDE1234F)</label>
                  <input
                    className={kycInput.pan && !/^[A-Z]{5}[0-9]{4}[A-Z]$/.test(kycInput.pan.trim()) ? 'input-invalid' : ''}
                    value={kycInput.pan}
                    onChange={(e) => setKycInput({ ...kycInput, pan: e.target.value.toUpperCase() })}
                    maxLength={10}
                  />
                  {kycInput.pan && !/^[A-Z]{5}[0-9]{4}[A-Z]$/.test(kycInput.pan.trim()) && (
                    <div className="field-error">Enter valid 10-character PAN (e.g. ABCDE1234F).</div>
                  )}
                </div>
                <div>
                  <label>12-Digit Aadhaar (Verhoeff Checksum)</label>
                  <input
                    className={kycInput.aadhaar && !/^\d{12}$/.test(kycInput.aadhaar.replace(/\s+/g, '')) ? 'input-invalid' : ''}
                    value={kycInput.aadhaar}
                    onChange={(e) => setKycInput({ ...kycInput, aadhaar: e.target.value })}
                    maxLength={14}
                  />
                  {kycInput.aadhaar && !/^\d{12}$/.test(kycInput.aadhaar.replace(/\s+/g, '')) && (
                    <div className="field-error">Enter valid 12-digit Aadhaar number.</div>
                  )}
                </div>
              </div>
              <div className="btn-row">
                <button
                  type="button"
                  className="gold"
                  onClick={async () => {
                    try {
                      const res = await api.checkIndianCompliance({
                        requestedAmount: Number(form.requestedAmount),
                        termMonths: Number(form.termMonths),
                        loanPurpose: form.loanPurpose,
                        creditScore: Number(form.creditScore),
                        foirPercent: Number(loanValidation.estDti.toFixed(2)) || 20,
                        aprPercent: 9.25,
                        pan: kycInput.pan,
                        aadhaar: kycInput.aadhaar,
                      }, auth.token);
                      setKycResult(res);
                    } catch (err) {
                      setError(err.message);
                    }
                  }}
                >
                  Verify KYC &amp; Generate RBI KFS Preview
                </button>
              </div>
              {kycResult?.kyc && kycResult?.kfs && (
                <div className="ai-box" style={{ marginTop: '0.85rem' }}>
                  <div>
                    <strong>KYC Status:</strong> {kycResult.kyc.ckycStatus} • Masked PAN: <strong>{kycResult.kyc.maskedPan}</strong> • Masked Aadhaar: <strong>{kycResult.kyc.maskedAadhaar}</strong>
                  </div>
                  <div style={{ marginTop: '0.35rem' }}>
                    <strong>{kycResult.kfs.cibilBand}</strong> • PSL: <strong>{kycResult.kfs.pslCategory}</strong> • Net Disbursal:{' '}
                    <strong>₹{Number(kycResult.kfs.netDisbursalInr).toLocaleString('en-IN')}</strong> (after 1% fee + 18% GST)
                  </div>
                </div>
              )}
            </section>

            <div className="grid-2">
              <section className="card">
                <h2 style={{ marginTop: 0 }}>Prepayment &amp; Foreclosure Savings</h2>
                <p style={{ fontSize: '0.84rem', color: 'var(--muted)' }}>
                  See how much interest and time you save by paying an extra monthly amount on your loan.
                </p>
                <label>Extra Monthly Payment ({formatMoney(extraMonthly)}/mo)</label>
                <input
                  type="range"
                  min="50"
                  max="2000"
                  step="50"
                  value={extraMonthly}
                  onChange={(e) => setExtraMonthly(Number(e.target.value))}
                />
                <div className="btn-row">
                  <button
                    type="button"
                    className="gold"
                    onClick={async () => {
                      try {
                        const res = await api.comparePrepayment({
                          requestedAmount: Number(form.requestedAmount),
                          termMonths: Number(form.termMonths),
                          aprPercent: 8.5,
                          extraMonthlyPayment: extraMonthly,
                        }, auth.token);
                        setPrepayResult(res);
                      } catch (err) {
                        setError(err.message);
                      }
                    }}
                  >
                    Calculate Foreclosure Savings
                  </button>
                </div>
                {prepayResult && (
                  <div className="ai-box" style={{ marginTop: '0.85rem' }}>
                    <div>
                      <strong>Standard ({form.termMonths}m):</strong> EMI {formatMoney(prepayResult.baseEmiUsd)}/mo • Interest {formatMoney(prepayResult.baseTotalInterestUsd)}
                    </div>
                    <div style={{ marginTop: '0.35rem', color: 'var(--emerald)' }}>
                      <strong>With +{formatMoney(extraMonthly)}/mo:</strong> Finish in <strong>{prepayResult.acceleratedMonths} months</strong> ({prepayResult.monthsSaved} months early) • Save{' '}
                      <strong>{formatMoney(prepayResult.interestSavedUsd)}</strong> in interest!
                    </div>
                    <div style={{ marginTop: '0.35rem', fontSize: '0.81rem', color: 'var(--muted)' }}>
                      Or extend to {prepayResult.extendedTermMonths}m for lower EMI: {formatMoney(prepayResult.extendedEmiUsd)}/mo
                    </div>
                  </div>
                )}
              </section>

              <section className="card">
                <h2 style={{ marginTop: 0 }}>Pre-Submission Counter-Offer &amp; Readiness</h2>
                <p style={{ fontSize: '0.84rem', color: 'var(--muted)' }}>
                  Check your 4-point underwriting readiness and preview 3 smart restructuring options before applying.
                </p>
                <div style={{ display: 'flex', flexWrap: 'wrap', gap: '0.45rem', marginBottom: '0.75rem' }}>
                  <span className={`fraud-pill ${Number(form.creditScore) >= 700 ? 'CLEAR' : 'REVIEW_REQUIRED'}`}>
                    Score {form.creditScore} {Number(form.creditScore) >= 700 ? '✓ Prime' : '• Review'}
                  </span>
                  <span className={`fraud-pill ${loanValidation.estDti <= 43 ? 'CLEAR' : 'HIGH_FRAUD_RISK'}`}>
                    DTI {loanValidation.estDti.toFixed(1)}% {loanValidation.estDti <= 43 ? '✓ <=43%' : '• High'}
                  </span>
                  <span className={`fraud-pill ${kycResult?.kyc?.panValid && kycResult?.kyc?.aadhaarValid ? 'CLEAR' : 'REVIEW_REQUIRED'}`}>
                    KYC {kycResult?.kyc?.panValid && kycResult?.kyc?.aadhaarValid ? '✓ Verified' : '• Pending'}
                  </span>
                  <span className={`fraud-pill ${statementResult ? 'CLEAR' : 'REVIEW_REQUIRED'}`}>
                    Statement {statementResult ? `✓ ${statementResult.readinessScore}/100` : '• Unscanned'}
                  </span>
                </div>
                <div className="btn-row">
                  <button
                    type="button"
                    className="secondary"
                    onClick={async () => {
                      try {
                        const res = await api.previewCounterOffer({
                          requestedAmount: Number(form.requestedAmount),
                          termMonths: Number(form.termMonths),
                          loanPurpose: form.loanPurpose,
                          annualIncome: Number(form.annualIncome),
                          creditScore: Number(form.creditScore),
                          documentText: form.documentText,
                        }, auth.token);
                        setPlaygroundCo(res);
                      } catch (err) {
                        setError(err.message);
                      }
                    }}
                  >
                    Preview 3 Counter-Offers
                  </button>
                </div>
                {playgroundCo?.options && (
                  <div style={{ marginTop: '0.75rem', display: 'grid', gap: '0.45rem' }}>
                    {playgroundCo.options.map((opt) => (
                      <div key={opt.optionType} style={{ display: 'flex', justifyContent: 'space-between', alignItems: 'center', padding: '0.5rem 0.65rem', border: '1px solid var(--border)', borderRadius: '8px', fontSize: '0.8rem' }}>
                        <span>
                          <strong>{opt.title}:</strong> {formatMoney(opt.suggestedAmountUsd)} • {opt.suggestedTermMonths}m (FOIR {opt.resultingFoirPercent}%)
                        </span>
                        <button
                          type="button"
                          className="ghost small"
                          onClick={() => {
                            setForm((f) => ({
                              ...f,
                              requestedAmount: String(Math.round(Number(opt.suggestedAmountUsd))),
                              termMonths: String(opt.suggestedTermMonths),
                            }));
                            setActiveTab('apply');
                            setNotice(`Applied "${opt.title}" to your Credit Application.`);
                          }}
                        >
                          Use
                        </button>
                      </div>
                    ))}
                  </div>
                )}
              </section>
            </div>

            <div className="grid-2">
              <section className="card">
                <h2 style={{ marginTop: 0 }}>Python Multi-Model Ensemble &amp; What-If Optimizer</h2>
                <p style={{ fontSize: '0.84rem', color: 'var(--muted)' }}>
                  Runs LogisticRegression + GradientBoosting + RandomForest ensemble scoring and computes counterfactual PD drops.
                </p>
                <div className="btn-row">
                  <button
                    type="button"
                    className="gold"
                    onClick={async () => {
                      try {
                        const res = await api.runMlWhatIf({
                          amount: Number(form.requestedAmount),
                          tenureMonths: Number(form.termMonths),
                          annualIncome: Number(form.annualIncome),
                          creditScore: Number(form.creditScore),
                          debtToIncomeRatio: Number(loanValidation.estDti.toFixed(2)) || 20,
                          loanType: 'BUSINESS',
                        }, auth.token);
                        setWhatIfResult(res);
                      } catch (err) { setError(err.message); }
                    }}
                  >
                    Run Python Ensemble &amp; What-If
                  </button>
                </div>
                {whatIfResult && (
                  <div className="ai-box" style={{ marginTop: '0.85rem' }}>
                    <div style={{ display: 'flex', justifyContent: 'space-between', flexWrap: 'wrap', gap: '0.4rem', marginBottom: '0.45rem' }}>
                      <strong>Ensemble PD: {whatIfResult.basePdPct}% ({whatIfResult.baseGrade})</strong>
                      <span className="role-chip">{whatIfResult.source}</span>
                    </div>
                    {whatIfResult.modelBreakdown && (
                      <div style={{ fontSize: '0.79rem', color: 'var(--muted)', marginBottom: '0.45rem' }}>
                        LogReg: <strong>{whatIfResult.modelBreakdown.logisticRegressionPdPct}%</strong> • GradientBoosting:{' '}
                        <strong>{whatIfResult.modelBreakdown.gradientBoostingPdPct}%</strong> • RandomForest:{' '}
                        <strong>{whatIfResult.modelBreakdown.randomForestPdPct}%</strong> • Confidence:{' '}
                        <strong>{whatIfResult.modelBreakdown.ensembleConfidencePct}%</strong>
                      </div>
                    )}
                    <div style={{ display: 'grid', gap: '0.35rem' }}>
                      {(whatIfResult.whatIfScenarios || []).map((sc) => (
                        <div key={sc.action} style={{ display: 'flex', justifyContent: 'space-between', fontSize: '0.8rem', padding: '0.35rem 0.5rem', border: '1px solid var(--border)', borderRadius: '6px' }}>
                          <span>{sc.action}</span>
                          <span><strong>{sc.newPdPct}%</strong> ({sc.newGrade}, {sc.pdDeltaPct >= 0 ? `+${sc.pdDeltaPct}` : sc.pdDeltaPct}%)</span>
                        </div>
                      ))}
                    </div>
                  </div>
                )}
              </section>

              <section className="card">
                <h2 style={{ marginTop: 0 }}>Python NLP Document Risk &amp; GSTIN Extractor</h2>
                <p style={{ fontSize: '0.84rem', color: 'var(--muted)' }}>
                  Extracts GSTINs, peak figures, and positive/negative credit risk signals from your statement text.
                </p>
                <div className="btn-row">
                  <button
                    type="button"
                    className="secondary"
                    onClick={async () => {
                      try {
                        const res = await api.runNlpRisk(statementInput || form.documentText, auth.token);
                        setNlpRiskResult(res);
                      } catch (err) { setError(err.message); }
                    }}
                  >
                    Run Python NLP Extractor
                  </button>
                </div>
                {nlpRiskResult && (
                  <div className="ai-box" style={{ marginTop: '0.85rem', fontSize: '0.81rem' }}>
                    <div style={{ display: 'flex', justifyContent: 'space-between', alignItems: 'center', marginBottom: '0.35rem' }}>
                      <strong>NLP Risk Score: {nlpRiskResult.nlpRiskScore}/100</strong>
                      <span className={`fraud-pill ${nlpRiskResult.verdict === 'CLEAR_VERIFIED' ? 'CLEAR' : 'REVIEW_REQUIRED'}`}>{nlpRiskResult.verdict}</span>
                    </div>
                    <div>Positive Signals: <strong>{(nlpRiskResult.positiveSignals || []).join(', ') || 'None'}</strong></div>
                    <div>Negative Signals: <strong>{(nlpRiskResult.negativeSignals || []).join(', ') || 'None'}</strong></div>
                    {(nlpRiskResult.detectedGstins || []).length > 0 && (
                      <div>Detected GSTINs: <strong>{nlpRiskResult.detectedGstins.join(', ')}</strong></div>
                    )}
                  </div>
                )}
              </section>
            </div>

            <div className="grid-2">
              <section className="card">
                <h2 style={{ marginTop: 0 }}>Loan Time Machine (Month-by-Month Stress)</h2>
                <p style={{ fontSize: '0.84rem', color: 'var(--muted)' }}>
                  Pick life or rate events to see which months your budget gets tight and get a safer loan suggestion.
                </p>
                <div style={{ display: 'flex', gap: '0.85rem', flexWrap: 'wrap', marginBottom: '0.75rem', fontSize: '0.82rem' }}>
                  <label style={{ margin: 0, display: 'flex', alignItems: 'center', gap: '0.3rem' }}>
                    <input type="checkbox" checked={tmEvents.salaryDrops20} onChange={(e) => setTmEvents({ ...tmEvents, salaryDrops20: e.target.checked })} style={{ width: 'auto' }} /> Salary drops 20%
                  </label>
                  <label style={{ margin: 0, display: 'flex', alignItems: 'center', gap: '0.3rem' }}>
                    <input type="checkbox" checked={tmEvents.rateRises2} onChange={(e) => setTmEvents({ ...tmEvents, rateRises2: e.target.checked })} style={{ width: 'auto' }} /> Rate rises 2%
                  </label>
                  <label style={{ margin: 0, display: 'flex', alignItems: 'center', gap: '0.3rem' }}>
                    <input type="checkbox" checked={tmEvents.seasonalDip} onChange={(e) => setTmEvents({ ...tmEvents, seasonalDip: e.target.checked })} style={{ width: 'auto' }} /> Seasonal dip (-15%)
                  </label>
                </div>
                <div className="btn-row">
                  <button
                    type="button"
                    className="gold"
                    onClick={async () => {
                      try {
                        const res = await api.runLoanTimeMachine({
                          amount: Number(form.requestedAmount),
                          termMonths: Number(form.termMonths),
                          annualRatePct: 9.5,
                          monthlyIncome: Number(form.annualIncome) / 12,
                          existingMonthlyEmi: 600,
                          ...tmEvents,
                        }, auth.token);
                        setTmResult(res);
                      } catch (err) { setError(err.message); }
                    }}
                  >
                    Run Time Machine
                  </button>
                </div>
                {tmResult && (
                  <div className="ai-box" style={{ marginTop: '0.85rem' }}>
                    <div style={{ fontSize: '0.83rem', marginBottom: '0.45rem' }}>
                      <strong>AI Explanation:</strong> {tmResult.aiExplanation}
                    </div>
                    <div style={{ display: 'grid', gridTemplateColumns: 'repeat(auto-fill, minmax(95px, 1fr))', gap: '0.35rem' }}>
                      {(tmResult.timeline || []).slice(0, 12).map((m) => (
                        <div key={m.month} style={{ padding: '0.35rem', borderRadius: '6px', border: `1px solid ${m.tight ? '#f87171' : 'var(--emerald)'}`, fontSize: '0.73rem' }}>
                          <div><strong>M{m.month}</strong> {m.tight ? '⚠ Tight' : '✓ OK'}</div>
                          <div>DTI {m.dtiPct}%</div>
                        </div>
                      ))}
                    </div>
                  </div>
                )}
              </section>

              <section className="card">
                <h2 style={{ marginTop: 0 }}>Cash-Flow Heartbeat &amp; EMI Date</h2>
                <p style={{ fontSize: '0.84rem', color: 'var(--muted)' }}>
                  Visualizes monthly income, EMI outflow, bounces, and seasonal dips to suggest the safest EMI date.
                </p>
                <div className="btn-row">
                  <button
                    type="button"
                    className="secondary"
                    onClick={async () => {
                      try {
                        const res = await api.getCashFlowHeartbeat({
                          monthlyIncome: Number(form.annualIncome) / 12,
                          emiAmount: Math.max(500, Math.round(loanValidation.estMonthly || 1200)),
                          bouncedPayments: 1,
                        }, auth.token);
                        setHeartbeatResult(res);
                      } catch (err) { setError(err.message); }
                    }}
                  >
                    Analyze Cash-Flow Heartbeat
                  </button>
                </div>
                {heartbeatResult && (
                  <div className="ai-box" style={{ marginTop: '0.85rem' }}>
                    <div style={{ fontSize: '0.83rem', color: 'var(--emerald)', marginBottom: '0.45rem' }}>
                      <strong>Suggested EMI Date:</strong> {heartbeatResult.recommendedEmiDebitDay}
                    </div>
                    <div style={{ display: 'grid', gridTemplateColumns: 'repeat(auto-fit, minmax(110px, 1fr))', gap: '0.4rem' }}>
                      {(heartbeatResult.beats || []).map((b) => (
                        <div key={b.month} style={{ padding: '0.4rem', borderRadius: '6px', border: `1px solid ${b.bounces > 0 ? '#f87171' : 'var(--border)'}`, fontSize: '0.75rem' }}>
                          <div style={{ fontWeight: 700 }}>{b.month} {b.seasonalDip ? '• Dip' : ''}</div>
                          <div>In: {formatMoney(b.income)}</div>
                          <div>EMI: {formatMoney(b.emiOutflow)}</div>
                          {b.bounces > 0 && <div style={{ color: '#f87171' }}>Bounce: {b.bounces}</div>}
                        </div>
                      ))}
                    </div>
                  </div>
                )}
              </section>
            </div>
          </div>
        )}

        {activeTab === 'feedback' && (
          <div className="grid-2">
            <section className="card">
              <h2 style={{ marginTop: 0 }}>Share Platform Feedback</h2>
              {fbNotice && <div className="preview-bar" style={{ marginBottom: '0.75rem' }}>{fbNotice}</div>}
              <form onSubmit={handleFeedbackSubmit}>
                <div className="form-row-2">
                  <div>
                    <label>Your Name</label>
                    <input
                      value={fbForm.authorName}
                      onChange={(e) => setFbForm({ ...fbForm, authorName: e.target.value })}
                      placeholder={auth.fullName || 'Your Name'}
                      required
                      minLength={2}
                    />
                  </div>
                  <div>
                    <label>Role</label>
                    <select value={fbForm.authorRole} onChange={(e) => setFbForm({ ...fbForm, authorRole: e.target.value })}>
                      <option value="Applicant">Applicant</option>
                      <option value="Loan Officer">Loan Officer</option>
                      <option value="Underwriter">Underwriter</option>
                      <option value="Admin">Admin</option>
                      <option value="Reviewer">Reviewer</option>
                    </select>
                  </div>
                </div>
                <label>Rating</label>
                <div style={{ display: 'flex', gap: '0.4rem', marginBottom: '0.5rem' }}>
                  {[1, 2, 3, 4, 5].map((star) => (
                    <button
                      key={star}
                      type="button"
                      className={`star-btn ${fbForm.rating >= star ? 'active' : ''}`}
                      onClick={() => setFbForm({ ...fbForm, rating: star })}
                    >
                      ★ {star}
                    </button>
                  ))}
                </div>
                <label>Feedback</label>
                <textarea
                  rows="3"
                  value={fbForm.comment}
                  onChange={(e) => setFbForm({ ...fbForm, comment: e.target.value })}
                  placeholder="Share your experience with IntelliCredit AI..."
                  required
                  minLength={4}
                />
                <div className="btn-row">
                  <button type="submit" className="gold" disabled={fbBusy}>
                    {fbBusy ? 'Submitting...' : 'Submit Feedback'}
                  </button>
                </div>
              </form>
            </section>
            <section className="card">
              <div className="card-header">
                <h2 style={{ margin: 0 }}>Recent Reviews</h2>
                <span className="role-chip">{feedbackList.length} saved</span>
              </div>
              <div className="feedback-list">
                {feedbackList.map((fb) => (
                  <div key={fb.id} className="feedback-item">
                    <div style={{ display: 'flex', justifyContent: 'space-between', alignItems: 'center', marginBottom: '0.25rem' }}>
                      <strong>{fb.authorName} <span style={{ fontWeight: 400, color: 'var(--muted)', fontSize: '0.8rem' }}>• {fb.authorRole}</span></strong>
                      <span style={{ color: 'var(--gold)', fontSize: '0.85rem' }}>{'★'.repeat(fb.rating || 5)}</span>
                    </div>
                    <div style={{ fontSize: '0.85rem', color: 'var(--muted)' }}>{fb.comment}</div>
                  </div>
                ))}
                {feedbackList.length === 0 && (
                  <div style={{ fontSize: '0.85rem', color: 'var(--muted)' }}>No reviews yet.</div>
                )}
              </div>
            </section>

            <section className="card">
              <div className="card-header">
                <h2 style={{ margin: 0 }}>Consent Centre (DPDP / RBI AA)</h2>
                <button type="button" className="ghost small" onClick={() => api.listMyConsents(auth.token).then(setConsents).catch(() => {})}>
                  Refresh
                </button>
              </div>
              <div className="btn-row" style={{ marginTop: 0, marginBottom: '0.6rem' }}>
                {['BUREAU_CIBIL', 'ACCOUNT_AGGREGATOR_BANK', 'GST_RETURNS'].map((sc) => (
                  <button
                    key={sc}
                    type="button"
                    className="secondary small"
                    onClick={async () => {
                      try {
                        await api.grantConsent({ dataScope: sc, purpose: 'Credit underwriting & monitoring' }, auth.token);
                        setConsents(await api.listMyConsents(auth.token));
                        setNotice(`Granted ${sc} consent.`);
                      } catch (err) { setError(err.message); }
                    }}
                  >
                    + Grant {sc}
                  </button>
                ))}
              </div>
              <div className="event-feed">
                {consents.map((c) => (
                  <div key={c.id} className="event-row" style={{ alignItems: 'center' }}>
                    <span><strong>{c.dataScope}</strong> • {c.purpose} • Expires {c.expiresOn} ({c.status})</span>
                    {c.status === 'ACTIVE' && (
                      <button
                        type="button"
                        className="danger small"
                        onClick={async () => {
                          await api.withdrawConsent(c.id, auth.token);
                          setConsents(await api.listMyConsents(auth.token));
                          setNotice(`Withdrew ${c.dataScope} consent.`);
                        }}
                      >
                        Withdraw
                      </button>
                    )}
                  </div>
                ))}
                {consents.length === 0 && <div style={{ fontSize: '0.82rem', color: 'var(--muted)' }}>No active consents recorded yet. Grant above to view or withdraw anytime.</div>}
              </div>
            </section>

            <section className="card">
              <div className="card-header">
                <h2 style={{ margin: 0 }}>Grievance Redressal Desk</h2>
                <button
                  type="button"
                  className="ghost small"
                  onClick={() => (isStaff ? api.listAllGrievances(auth.token) : api.listMyGrievances(auth.token)).then(setGrievances).catch(() => {})}
                >
                  Load Tickets
                </button>
              </div>
              <div style={{ fontSize: '0.8rem', color: 'var(--muted)', marginBottom: '0.5rem' }}>
                Nodal Officer: <strong>Priya Sharma</strong> (<code>intellicreditai.support@gmail.com</code>) • 48-hour SLA
              </div>
              <form
                onSubmit={async (e) => {
                  e.preventDefault();
                  try {
                    await api.createGrievance(grievanceForm, auth.token);
                    setGrievanceForm({ subject: '', description: '' });
                    setGrievances(await (isStaff ? api.listAllGrievances(auth.token) : api.listMyGrievances(auth.token)));
                    setNotice('Grievance ticket filed with Nodal Officer.');
                  } catch (err) { setError(err.message); }
                }}
              >
                <input placeholder="Ticket Subject" value={grievanceForm.subject} onChange={(e) => setGrievanceForm({ ...grievanceForm, subject: e.target.value })} required minLength={3} />
                <textarea rows="2" style={{ marginTop: '0.4rem' }} placeholder="Describe your issue..." value={grievanceForm.description} onChange={(e) => setGrievanceForm({ ...grievanceForm, description: e.target.value })} required minLength={5} />
                <div className="btn-row">
                  <button type="submit" className="gold small">File Grievance Ticket</button>
                </div>
              </form>
              <div className="event-feed" style={{ marginTop: '0.6rem' }}>
                {grievances.map((g) => (
                  <div key={g.id} className="event-row" style={{ alignItems: 'center' }}>
                    <span><strong>#{g.id} {g.subject}</strong> — {g.status}</span>
                    {isStaff && g.status !== 'RESOLVED' && (
                      <button
                        type="button"
                        className="success small"
                        onClick={async () => {
                          await api.resolveGrievance(g.id, { status: 'RESOLVED', resolutionNote: 'Resolved by Grievance Desk' }, auth.token);
                          setGrievances(await api.listAllGrievances(auth.token));
                        }}
                      >
                        Resolve
                      </button>
                    )}
                  </div>
                ))}
              </div>
            </section>
          </div>
        )}

        {activeTab === 'profile' && (
          <div className="grid-2">
            <section className="card">
              <div className="card-header">
                <h2 style={{ margin: 0 }}>My Profile Card</h2>
                <div style={{ display: 'flex', gap: '0.4rem', alignItems: 'center' }}>
                  <span className="role-chip">{profileData?.role || auth.role}</span>
                  <span className="fraud-pill CLEAR">{profileData?.emailVerified !== false ? 'OTP VERIFIED' : 'UNVERIFIED'}</span>
                </div>
              </div>
              <form
                onSubmit={async (e) => {
                  e.preventDefault();
                  setError('');
                  if (profileForm.phoneNumber && !/^\d{10}$/.test(profileForm.phoneNumber.trim())) {
                    setError('Phone number must be 10 digits.');
                    return;
                  }
                  if (profileForm.panNumber && !/^[A-Z]{5}[0-9]{4}[A-Z]$/.test(profileForm.panNumber.trim())) {
                    setError('PAN must match 10-character format (e.g. ABCDE1234F).');
                    return;
                  }
                  setProfileBusy(true);
                  try {
                    const updated = await api.updateMyProfile(profileForm, auth.token);
                    setProfileData(updated);
                    persistAuth({ ...auth, fullName: updated.fullName, phoneNumber: updated.phoneNumber, city: updated.city });
                    setNotice('Profile details saved securely.');
                  } catch (err) {
                    setError(err.message);
                  } finally {
                    setProfileBusy(false);
                  }
                }}
              >
                <div className="form-row-2">
                  <div>
                    <label>Full Name</label>
                    <input value={profileForm.fullName} onChange={(e) => setProfileForm({ ...profileForm, fullName: e.target.value })} required minLength={2} />
                  </div>
                  <div>
                    <label>Verified Email</label>
                    <input value={profileData?.email || auth.email} disabled />
                  </div>
                </div>
                <div className="form-row-2">
                  <div>
                    <label>Phone Number</label>
                    <input value={profileForm.phoneNumber} onChange={(e) => setProfileForm({ ...profileForm, phoneNumber: e.target.value })} placeholder="10-digit mobile" />
                  </div>
                  <div>
                    <label>City</label>
                    <input value={profileForm.city} onChange={(e) => setProfileForm({ ...profileForm, city: e.target.value })} placeholder="City" />
                  </div>
                </div>
                <div className="form-row-2">
                  <div>
                    <label>Employment Type</label>
                    <select value={profileForm.employmentType} onChange={(e) => setProfileForm({ ...profileForm, employmentType: e.target.value })}>
                      <option value="Salaried">Salaried</option>
                      <option value="Self-Employed">Self-Employed</option>
                      <option value="Business Owner / MSME">Business Owner / MSME</option>
                      <option value="Professional">Professional</option>
                    </select>
                  </div>
                  <div>
                    <label>PAN / Tax ID</label>
                    <input value={profileForm.panNumber} onChange={(e) => setProfileForm({ ...profileForm, panNumber: e.target.value.toUpperCase() })} placeholder="ABCDE1234F" maxLength={16} />
                  </div>
                </div>
                <div className="btn-row">
                  <button type="submit" className="gold" disabled={profileBusy}>
                    {profileBusy ? 'Saving...' : 'Save Profile'}
                  </button>
                </div>
              </form>
            </section>

            <section className="card">
              <div className="card-header">
                <h2 style={{ margin: 0 }}>Security, Privacy &amp; Data Service</h2>
                <span className="fraud-pill CLEAR">TLS + JWT + OTP</span>
              </div>
              <div className="ai-box" style={{ marginTop: 0 }}>
                <div style={{ fontSize: '0.85rem', display: 'grid', gap: '0.45rem' }}>
                  <div><strong>Account Status:</strong> {profileData?.approvalStatus || 'APPROVED'}</div>
                  <div><strong>Email OTP Verification:</strong> {profileData?.emailVerified !== false ? 'Verified via Gmail Security Relay' : 'Pending'}</div>
                  <div><strong>Session Security:</strong> Stateless HS256 JWT + Redis Refresh Token &amp; Brute-Force Lockout</div>
                  <div><strong>Data Access Scope:</strong> Strict RBAC ({auth.role}) — You only see your own applications &amp; audit logs</div>
                  {profileData?.createdAt && <div><strong>Member Since:</strong> {new Date(profileData.createdAt).toLocaleDateString()}</div>}
                </div>
              </div>
              <div className="btn-row" style={{ marginTop: '0.9rem' }}>
                <button type="button" className="secondary" onClick={() => setPwModalOpen(true)}>
                  Change Password
                </button>
                <button
                  type="button"
                  className="ghost"
                  onClick={() => {
                    const exportObj = {
                      exportedAt: new Date().toISOString(),
                      profile: profileData || { fullName: auth.fullName, email: auth.email, role: auth.role },
                      applications: loans,
                    };
                    const blob = new Blob([JSON.stringify(exportObj, null, 2)], { type: 'application/json;charset=utf-8;' });
                    const url = URL.createObjectURL(blob);
                    const a = document.createElement('a');
                    a.href = url;
                    a.download = `intellicredit-my-data-${new Date().toISOString().slice(0, 10)}.json`;
                    a.click();
                    URL.revokeObjectURL(url);
                    setNotice('Downloaded your personal credit & profile data archive (.json).');
                  }}
                >
                  Download My Credit Data (.json)
                </button>
              </div>
            </section>

            <section className="card">
              <div className="card-header">
                <h2 style={{ margin: 0 }}>Consent Centre (DPDP / RBI AA)</h2>
                <button type="button" className="ghost small" onClick={() => api.listMyConsents(auth.token).then(setConsents).catch(() => {})}>
                  Refresh
                </button>
              </div>
              <div className="btn-row" style={{ marginTop: 0, marginBottom: '0.6rem' }}>
                {['BUREAU_CIBIL', 'ACCOUNT_AGGREGATOR_BANK', 'GST_RETURNS'].map((sc) => (
                  <button
                    key={sc}
                    type="button"
                    className="secondary small"
                    onClick={async () => {
                      try {
                        await api.grantConsent({ dataScope: sc, purpose: 'Credit underwriting & monitoring' }, auth.token);
                        setConsents(await api.listMyConsents(auth.token));
                        setNotice(`Granted ${sc} consent.`);
                      } catch (err) { setError(err.message); }
                    }}
                  >
                    + Grant {sc}
                  </button>
                ))}
              </div>
              <div className="event-feed">
                {consents.map((c) => (
                  <div key={c.id} className="event-row" style={{ alignItems: 'center' }}>
                    <span><strong>{c.dataScope}</strong> • {c.purpose} • Expires {c.expiresOn} ({c.status})</span>
                    {c.status === 'ACTIVE' && (
                      <button
                        type="button"
                        className="danger small"
                        onClick={async () => {
                          await api.withdrawConsent(c.id, auth.token);
                          setConsents(await api.listMyConsents(auth.token));
                          setNotice(`Withdrew ${c.dataScope} consent.`);
                        }}
                      >
                        Withdraw
                      </button>
                    )}
                  </div>
                ))}
                {consents.length === 0 && <div style={{ fontSize: '0.82rem', color: 'var(--muted)' }}>No active consents recorded yet. Grant above to view or withdraw anytime.</div>}
              </div>
            </section>

            <section className="card">
              <div className="card-header">
                <h2 style={{ margin: 0 }}>Grievance Redressal Desk</h2>
                <button
                  type="button"
                  className="ghost small"
                  onClick={() => (isStaff ? api.listAllGrievances(auth.token) : api.listMyGrievances(auth.token)).then(setGrievances).catch(() => {})}
                >
                  Load Tickets
                </button>
              </div>
              <div style={{ fontSize: '0.8rem', color: 'var(--muted)', marginBottom: '0.5rem' }}>
                Nodal Officer: <strong>Priya Sharma</strong> (<code>intellicreditai.support@gmail.com</code>) • 48-hour SLA
              </div>
              <form
                onSubmit={async (e) => {
                  e.preventDefault();
                  try {
                    await api.createGrievance(grievanceForm, auth.token);
                    setGrievanceForm({ subject: '', description: '' });
                    setGrievances(await (isStaff ? api.listAllGrievances(auth.token) : api.listMyGrievances(auth.token)));
                    setNotice('Grievance ticket filed with Nodal Officer.');
                  } catch (err) { setError(err.message); }
                }}
              >
                <input placeholder="Ticket Subject" value={grievanceForm.subject} onChange={(e) => setGrievanceForm({ ...grievanceForm, subject: e.target.value })} required minLength={3} />
                <textarea rows="2" style={{ marginTop: '0.4rem' }} placeholder="Describe your issue..." value={grievanceForm.description} onChange={(e) => setGrievanceForm({ ...grievanceForm, description: e.target.value })} required minLength={5} />
                <div className="btn-row">
                  <button type="submit" className="gold small">File Grievance Ticket</button>
                </div>
              </form>
              <div className="event-feed" style={{ marginTop: '0.6rem' }}>
                {grievances.map((g) => (
                  <div key={g.id} className="event-row" style={{ alignItems: 'center' }}>
                    <span><strong>#{g.id} {g.subject}</strong> — {g.status}</span>
                    {isStaff && g.status !== 'RESOLVED' && (
                      <button
                        type="button"
                        className="success small"
                        onClick={async () => {
                          await api.resolveGrievance(g.id, { status: 'RESOLVED', resolutionNote: 'Resolved by Grievance Desk' }, auth.token);
                          setGrievances(await api.listAllGrievances(auth.token));
                        }}
                      >
                        Resolve
                      </button>
                    )}
                  </div>
                ))}
              </div>
            </section>
          </div>
        )}
      </main>
      {roleGuideOpen && (
        <div className="auth-modal-backdrop" onClick={() => setRoleGuideOpen(false)}>
          <div className="card auth-modal-card wide" onClick={(e) => e.stopPropagation()}>
            {(() => {
              const item = ROLE_CATALOGUE[auth.role] || ROLE_CATALOGUE.APPLICANT;
              return (
                <>
                  <div className="card-header">
                    <div>
                      <h3 style={{ margin: 0 }}>{item.label} Portal Guide — How to Use, Do&apos;s &amp; Don&apos;ts</h3>
                      <div style={{ fontSize: '0.8rem', color: 'var(--muted)' }}>{item.tagline}</div>
                    </div>
                    <button type="button" className="ghost small" onClick={() => setRoleGuideOpen(false)}>✕ Close</button>
                  </div>
                  <div className="preview-bar" style={{ marginTop: 0, marginBottom: '0.75rem' }}>
                    <strong>What This Solves:</strong> {item.solves}
                  </div>
                  <div className="ai-box" style={{ marginTop: 0, marginBottom: '0.75rem' }}>
                    <strong>Step-by-Step Instructions</strong>
                    <div style={{ marginTop: '0.4rem', display: 'grid', gap: '0.35rem', fontSize: '0.82rem', color: 'var(--muted)' }}>
                      {item.howToUse.map((s) => <div key={s}>{s}</div>)}
                    </div>
                  </div>
                  <div className="ai-box" style={{ marginTop: 0, marginBottom: '0.75rem' }}>
                    <strong>Do&apos;s &amp; Don&apos;ts</strong>
                    <div style={{ marginTop: '0.4rem', display: 'grid', gap: '0.3rem', fontSize: '0.81rem' }}>
                      {item.dos.map((d) => <div key={d} style={{ color: 'var(--emerald)' }}>✓ DO: {d}</div>)}
                      {item.donts.map((d) => <div key={d} style={{ color: '#f87171' }}>✕ DON&apos;T: {d}</div>)}
                    </div>
                  </div>
                  <div className="ai-box" style={{ marginTop: 0 }}>
                    <strong>Worked Example:</strong> {item.example}
                  </div>
                </>
              );
            })()}
          </div>
        </div>
      )}
    </>
  );
}
