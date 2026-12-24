const franceB2bDemo = (() => {
  const params = new URLSearchParams(location.search);
  const localFile = location.protocol === 'file:';
  const invoiceId = 'FR-B2B-000f34-euf';
  const key = 'vertex-ap:' + invoiceId + ':';
  const replacementKey = key + 'replacement';
  const replacementFromUrl = params.get('replacement');
  let localReplacement = ['issued', 'approved', 'payment-sent', 'payment-received', 'closed'].includes(replacementFromUrl)
    ? replacementFromUrl : '';
  const replacementState = () => localFile ? localReplacement : sessionStorage.getItem(replacementKey);
  const requested = params.get('scenario');
  const vatCorrection = requested === 'vat-correction' && Boolean(replacementState());
  const vatMismatch = !vatCorrection && (requested === 'vat-mismatch' || requested === 'vat-correction');
  const scenario = vatCorrection ? 'vat-correction' : vatMismatch ? 'vat-mismatch' : '';
  const code = vatMismatch ? '207' : '205';
  let received = (params.get('response') || params.get('approval')) === code;

  function isReceived() {
    if (vatCorrection) return ['approved', 'payment-sent', 'payment-received', 'closed'].includes(replacementState());
    if (!localFile) return sessionStorage.getItem(key + code) === 'received';
    return received || (vatMismatch && Boolean(localReplacement));
  }

  function setReplacementState(state) {
    if (localFile) localReplacement = state;
    else sessionStorage.setItem(replacementKey, state);
  }

  function updateLocalUrl() {
    const url = new URL(location.href);
    url.searchParams.delete('approval');
    if (received && !vatCorrection) url.searchParams.set('response', code);
    else url.searchParams.delete('response');
    if (localReplacement) url.searchParams.set('replacement', localReplacement);
    else url.searchParams.delete('replacement');
    history.replaceState(null, '', url);
  }

  return {
    vatMismatch,
    vatCorrection,
    code,
    invoiceId,
    replacementId: invoiceId + '-R1',
    paymentReference: 'SEPA-DEMO-912237351-R1',
    disputeReason: 'Invoice VAT is 10% (€1.00). The buyer PO expects 20% (€2.00).',
    hasReplacement() {
      return Boolean(replacementState());
    },
    isReceived,
    issueReplacement() {
      if (!vatMismatch || !isReceived() || replacementState()) return;
      setReplacementState('issued');
    },
    isPaymentSent() {
      return vatCorrection && ['payment-sent', 'payment-received', 'closed'].includes(replacementState());
    },
    isPaymentReceived() {
      return vatCorrection && ['payment-received', 'closed'].includes(replacementState());
    },
    isClosed() {
      return vatCorrection && replacementState() === 'closed';
    },
    sendPayment() {
      if (!vatCorrection || replacementState() !== 'approved') return;
      setReplacementState('payment-sent');
      if (localFile) updateLocalUrl();
    },
    confirmPaymentReceipt() {
      if (!vatCorrection || replacementState() !== 'payment-sent') return;
      setReplacementState('payment-received');
      if (localFile) updateLocalUrl();
    },
    closeReplacement() {
      if (!vatCorrection || replacementState() !== 'payment-received') return;
      setReplacementState('closed');
      if (localFile) updateLocalUrl();
    },
    setReceived(value) {
      received = value;
      if (vatCorrection) {
        setReplacementState(value ? 'approved' : 'issued');
      } else if (!localFile) {
        if (value) sessionStorage.setItem(key + code, 'received');
        else {
          sessionStorage.removeItem(key + code);
          if (vatMismatch) sessionStorage.removeItem(replacementKey);
        }
      }
      if (localFile) {
        if (vatMismatch && !value) localReplacement = '';
        updateLocalUrl();
      }
    },
    link(page, fragment = '', targetScenario = scenario) {
      const query = new URLSearchParams();
      if (targetScenario) query.set('scenario', targetScenario);
      if (localFile && targetScenario && localReplacement) query.set('replacement', localReplacement);
      if (localFile && targetScenario === scenario && !vatCorrection && received) query.set('response', code);
      return page + (query.size ? '?' + query : '') + fragment;
    }
  };
})();
