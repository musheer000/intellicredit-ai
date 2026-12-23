const API_BASE = '/api';

async function request(path, { method = 'GET', body, token, extraHeaders = {}, timeoutMs = 45000 } = {}) {
  const headers = { 'Content-Type': 'application/json', ...extraHeaders };
  if (token) headers.Authorization = `Bearer ${token}`;

  const controller = new AbortController();
  const timer = setTimeout(() => controller.abort(), timeoutMs);
  try {
    const res = await fetch(`${API_BASE}${path}`, {
      method,
      headers,
      body: body ? JSON.stringify(body) : undefined,
      signal: controller.signal,
    });

    if (!res.ok) {
      const err = await res.json().catch(() => ({}));
      throw new Error(err.error || `Request failed (${res.status})`);
    }
    return res.json();
  } catch (err) {
    if (err.name === 'AbortError') {
      throw new Error('Server is waking up or busy (request timed out). Please try again.');
    }
    throw err;
  } finally {
    clearTimeout(timer);
  }
}

export const api = {
  login: (email, password) => request('/auth/login', { method: 'POST', body: { email, password } }),
  sendRegisterOtp: (payload) => request('/auth/send-register-otp', { method: 'POST', body: payload, timeoutMs: 25000 }),
  register: (payload) => request('/auth/register', { method: 'POST', body: payload }),
  registerStaff: (payload) => request('/auth/register-staff', { method: 'POST', body: payload, timeoutMs: 25000 }),
  forgotPassword: (email) => request('/auth/forgot-password', { method: 'POST', body: { email }, timeoutMs: 25000 }),
  requestReactivation: (email, reason) =>
    request('/auth/request-reactivation', { method: 'POST', body: { email, reason }, timeoutMs: 25000 }),
  resetPassword: (payload) => request('/auth/reset-password', { method: 'POST', body: payload, timeoutMs: 25000 }),
  refresh: (refreshToken) => request('/auth/refresh', { method: 'POST', body: { refreshToken } }),
  logout: (token, refreshToken) =>
    request('/auth/logout', { method: 'POST', body: { refreshToken }, token }),
  changePassword: (currentPassword, newPassword, token) =>
    request('/auth/change-password', { method: 'POST', body: { currentPassword, newPassword }, token }),
  getMyProfile: (token) => request('/auth/me', { token }),
  updateMyProfile: (payload, token) =>
    request('/auth/me', { method: 'PATCH', body: payload, token }),
  createLoan: (payload, token, idempotencyKey) =>
    request('/loans', {
      method: 'POST',
      body: payload,
      token,
      extraHeaders: idempotencyKey ? { 'Idempotency-Key': idempotencyKey } : {},
    }),
  simulateLoan: (payload, token) =>
    request('/loans/simulate', { method: 'POST', body: payload, token }),
  listLoans: (token, status = '', page = 0) =>
    request(`/loans?size=10&page=${page}${status ? `&status=${status}` : ''}`, { token }),
  listMyLoans: (token, page = 0) => request(`/loans/my?size=10&page=${page}`, { token }),
  getSummary: (token) => request('/loans/summary', { token }),
  getAnalytics: (token) => request('/loans/analytics', { token }),
  listOfficers: (token) => request('/admin/officers', { token }),
  listUsers: (token) => request('/admin/users', { token }),
  listPendingStaff: (token) => request('/admin/pending-staff', { token }),
  approveStaff: (id, token) => request(`/admin/users/${id}/approve`, { method: 'PATCH', token }),
  rejectStaff: (id, token) => request(`/admin/users/${id}/reject`, { method: 'PATCH', token }),
  removeUserProfile: (id, token) => request(`/admin/users/${id}/remove`, { method: 'PATCH', token }),
  getTelemetry: (token) => request('/v1/admin/telemetry', { token }),
  createStaffUser: (payload, token) =>
    request('/admin/users', { method: 'POST', body: payload, token }),
  assignOfficer: (id, officerId, token) =>
    request(`/loans/${id}/assign`, { method: 'PATCH', body: { officerId }, token }),
  decideLoan: (id, status, decisionNotes, token) =>
    request(`/loans/${id}/decision`, { method: 'PATCH', body: { status, decisionNotes }, token }),
  autoDecideLoan: (id, token) =>
    request(`/loans/${id}/auto-decision`, { method: 'POST', token }),
  cancelLoan: (id, token) =>
    request(`/loans/${id}/cancel`, { method: 'PATCH', token }),
  submitApplicantDocuments: (id, documentNotes, token) =>
    request(`/loans/${id}/submit-documents`, { method: 'POST', body: { documentNotes }, token }),
  analyzeLoan: (id, documentText, token) =>
    request(`/ai/loans/${id}/analyze`, { method: 'POST', body: { documentText }, token }),
  getAuditLogs: (id, token) => request(`/loans/${id}/audit`, { token }),
  getRiskSimulation: (id, token) => request(`/loans/${id}/risk-simulation`, { token }),
  getLoanMlIntelligence: (id, token) => request(`/loans/${id}/ml-intelligence`, { token }),
  getRbiKfs: (id, token) => request(`/loans/${id}/rbi-kfs`, { token }),
  getCounterOffer: (id, token) => request(`/loans/${id}/counter-offer`, { token }),
  previewCounterOffer: (payload, token) =>
    request('/loans/counter-offer-preview', { method: 'POST', body: payload, token }),
  checkIndianCompliance: (payload, token) =>
    request('/loans/indian-compliance-check', { method: 'POST', body: payload, token }),
  comparePrepayment: (payload, token) =>
    request('/loans/prepayment-compare', { method: 'POST', body: payload, token }),
  getSampleMemo: () => request('/loans/sample-memo', { timeoutMs: 20000 }),
  getAppraisal: (id, token) => request(`/loans/${id}/appraisal`, { token }),
  runAppraisal: (id, payload, token) =>
    request(`/loans/${id}/appraisal`, { method: 'POST', body: payload, token }),
  getUnderwriterWorkbench: (id, mode, token) =>
    request(`/loans/${id}/underwriter-workbench?mode=${encodeURIComponent(mode || 'DEEP_DIVE')}`, { token }),
  runUnderwriterWorkbench: (id, payload, token) =>
    request(`/loans/${id}/underwriter-workbench`, { method: 'POST', body: payload, token }),
  getLifecycle: (id, token) => request(`/loans/${id}/lifecycle`, { token }),
  acceptSanction: (id, payload, token) =>
    request(`/loans/${id}/accept-sanction`, { method: 'POST', body: payload, token }),
  initiateDisbursement: (id, payload, token) =>
    request(`/loans/${id}/disbursement/initiate`, { method: 'POST', body: payload, token }),
  approveDisbursement: (id, token) =>
    request(`/loans/${id}/disbursement/approve`, { method: 'POST', token }),
  registerEmandate: (id, token) =>
    request(`/loans/${id}/emandate`, { method: 'POST', token }),
  recordPayment: (id, payload, token) =>
    request(`/loans/${id}/payments`, { method: 'POST', body: payload, token }),
  exitCoolingOff: (id, daysHeld, token) =>
    request(`/loans/${id}/cooling-off-exit`, { method: 'POST', body: { daysHeld }, token }),
  screenKycAml: (id, payload, token) =>
    request(`/loans/${id}/kyc-aml`, { method: 'POST', body: payload, token }),
  committeeVote: (id, payload, token) =>
    request(`/loans/${id}/committee/vote`, { method: 'POST', body: payload, token }),
  runDocForensics: (id, payload, token) =>
    request(`/loans/${id}/document-forensics`, { method: 'POST', body: payload, token }),
  addCoApplicant: (id, payload, token) =>
    request(`/loans/${id}/co-applicants`, { method: 'POST', body: payload, token }),
  updateCollections: (id, payload, token) =>
    request(`/loans/${id}/collections`, { method: 'POST', body: payload, token }),
  listMyConsents: (token) => request('/consents/my', { token }),
  grantConsent: (payload, token) =>
    request('/consents', { method: 'POST', body: payload, token }),
  withdrawConsent: (consentId, token) =>
    request(`/consents/${consentId}/withdraw`, { method: 'PATCH', token }),
  listMyGrievances: (token) => request('/grievances/my', { token }),
  listAllGrievances: (token) => request('/grievances', { token }),
  createGrievance: (payload, token) =>
    request('/grievances', { method: 'POST', body: payload, token }),
  resolveGrievance: (ticketId, payload, token) =>
    request(`/grievances/${ticketId}/resolve`, { method: 'PATCH', body: payload, token }),
  getModelMonitoring: (token) => request('/admin/model-monitoring', { token }),
  runLoanTimeMachine: (payload, token) =>
    request('/loans/time-machine', { method: 'POST', body: payload, token }),
  getDevilsAdvocate: (id, stance, token) =>
    request(`/loans/${id}/devils-advocate?stance=${encodeURIComponent(stance || 'APPROVED')}`, { token }),
  getEvidenceMemo: (id, token) => request(`/loans/${id}/evidence-memo`, { token }),
  getPathToApproval: (id, token) => request(`/loans/${id}/path-to-approval`, { token }),
  getCashFlowHeartbeat: (payload, token) =>
    request('/loans/cashflow-heartbeat', { method: 'POST', body: payload, token }),
  analyzeMoneyTrail: (id, payload, token) =>
    request(`/loans/${id}/money-trail`, { method: 'POST', body: payload || {}, token }),
  askVoiceGuide: (id, payload, token) =>
    request(`/loans/${id}/voice-guide`, { method: 'POST', body: payload, token }),
  runMlWhatIf: (payload, token) =>
    request('/ai/ml-whatif', { method: 'POST', body: payload, token }),
  runNlpRisk: (documentText, token) =>
    request('/ai/nlp-risk', { method: 'POST', body: { documentText }, token }),
  previewMlIntelligence: (payload, token) =>
    request('/loans/ml-preview', { method: 'POST', body: payload, token }),
  askPolicy: (question, token) =>
    request('/ai/policies/ask', { method: 'POST', body: { question }, token }),
  addPolicy: (payload, token) =>
    request('/ai/policies', { method: 'POST', body: payload, token }),
  listPolicies: (token) => request('/ai/policies', { token }),
  runCreditCoach: (payload, token) => request('/ai/credit-coach', { method: 'POST', body: payload, token }),
  analyzeStatement: (statementText, token) =>
    request('/ai/statement-insights', { method: 'POST', body: { statementText }, token }),
  getMarketRates: () => request('/ai/market-rates', { timeoutMs: 15000 }),
  listFeedback: () => request('/feedback', { timeoutMs: 15000 }),
  submitFeedback: (payload) => request('/feedback', { method: 'POST', body: payload, timeoutMs: 20000 }),
  fetchGraphQlRiskSnapshot: async () => {
    const res = await fetch('/graphql', {
      method: 'POST',
      headers: { 'Content-Type': 'application/json' },
      body: JSON.stringify({
        query: '{ portfolioRiskSnapshot { totalEventsProcessed uniqueLoansTracked fraudAlertsDetected approvedCount rejectedCount } }',
      }),
    });
    if (!res.ok) throw new Error('GraphQL Risk Service unavailable');
    const json = await res.json();
    return json.data?.portfolioRiskSnapshot;
  },
  simulateGraphQlRisk: async (input) => {
    const res = await fetch('/graphql', {
      method: 'POST',
      headers: { 'Content-Type': 'application/json' },
      body: JSON.stringify({
        query: `query($input: RiskSimulationInput!) {
          simulateCreditRisk(input: $input) {
            probabilityOfDefaultPct lossGivenDefaultPct expectedCreditLoss creditVar99 rarocPercent capitalVerdict
          }
        }`,
        variables: { input },
      }),
    });
    if (!res.ok) throw new Error('GraphQL Monte Carlo simulation failed');
    const json = await res.json();
    return json.data?.simulateCreditRisk;
  },
};
