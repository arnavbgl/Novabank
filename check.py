"""Smoke-test a running NovaBank demo (gateway on :8080). Adds fictional data.

Usage: python3 check.py
"""
import urllib.request, urllib.error, json, uuid, base64, datetime

BASE = 'http://127.0.0.1:8080/api/'

def api(path, key='', data=None, code=200):
    req = urllib.request.Request(
        BASE + path,
        json.dumps(data).encode() if data is not None else None,
        {'Authorization': key, 'Content-Type': 'application/json'})
    try:
        r = urllib.request.urlopen(req)
    except urllib.error.HTTPError as exc:
        r = exc
    raw = r.read()
    assert r.code == code, (path, r.code, raw)
    return json.loads(raw) if raw else None

def login(user, register=False):
    return api('register' if register else 'login',
               data=dict(email=user + '@nova.test', password='DemoBank42!', name='Test'))['token']

c, e, a = map(login, ['customer', 'employee', 'admin'])
new = login(uuid.uuid4().hex, register=True)

def act(key, kind, id=0, amount=0, detail='Demo reference', code=200, ref=None):
    return api('action', key, dict(kind=kind, id=id, amount=amount, detail=detail,
                                   ref=ref or str(uuid.uuid4())), code)

def request(kind, amount=0):
    act(new, kind, amount=amount)
    return api('state', new)['requests'][0]['id']

# 1x1 transparent PNG used as the fictional identity-proof upload.
TINY_PNG = base64.b64decode(
    'iVBORw0KGgoAAAANSUhEUgAAAAEAAAABCAQAAAC1HAwCAAAAC0lEQVR42mP8Xw8AAwMCAO+ip1sAAAAASUVORK5CYII=')

def kyc_multipart(key, application, code=200):
    boundary = '----novabank' + uuid.uuid4().hex
    body = b''
    body += ('--%s\r\nContent-Disposition: form-data; name="application"\r\n\r\n'
             % boundary).encode() + json.dumps(application).encode() + b'\r\n'
    body += ('--%s\r\nContent-Disposition: form-data; name="identityProof"; '
             'filename="aadhaar.png"\r\nContent-Type: image/png\r\n\r\n'
             % boundary).encode() + TINY_PNG + b'\r\n'
    body += ('--%s--\r\n' % boundary).encode()
    req = urllib.request.Request(
        BASE + 'kyc', body,
        {'Authorization': key,
         'Content-Type': 'multipart/form-data; boundary=' + boundary})
    try:
        r = urllib.request.urlopen(req)
    except urllib.error.HTTPError as exc:
        r = exc
    raw = r.read()
    assert r.code == code, ('kyc', r.code, raw)
    return json.loads(raw) if raw else None

def kyc_request(amount):
    # Simulator OTP: the demo code is returned in the response (no real SMS).
    otp = api('kyc/otp', new, dict(channel='mobile', destination='9876543210'))
    assert otp['demoCode'] == '123456' and otp['expiresInSeconds'] == 300, otp
    application = dict(
        firstName='Demo', middleName='Kumar', lastName='Customer',
        dateOfBirth='1990-05-17', gender='Male',
        fatherOrSpouseName='Father Customer', motherName='Mother Customer',
        maritalStatus='Single', nationality='Indian', residentialStatus='Resident',
        mobile='9876543210', email='demo@nova.test', mobileOtp=otp['demoCode'],
        panNumber='ABCDE1234F', form60=False,
        identityDocumentType='Aadhaar', identityDocumentNumber='123456789012',
        houseFlatNumber='Flat 4B', buildingStreet='123 Fictional Street',
        locality='Demo Nagar', city='Bengaluru', district='Bengaluru Urban',
        state='Karnataka', country='India', pinCode='560001',
        permanentSameAsCurrent=True,
        occupation='Software Engineer', employmentType='Salaried',
        employerName='Fictional Tech Pvt Ltd', annualIncomeRange='10-25 lakh',
        sourceOfIncome='Salary', taxResidency='India', politicallyExposed=False,
        declarationAccepted=True, consentAccepted=True, privacyAccepted=True,
        signatureName='Demo Kumar Customer', declarationPlace='Bengaluru',
        declarationDate=datetime.date.today().isoformat(),
        initialDeposit=amount)
    # Wrong OTP is rejected server-side and does not consume the real code.
    kyc_multipart(new, dict(application, mobileOtp='000000'), code=400)
    result = kyc_multipart(new, application)
    assert result['government_id_number'] == '••••9012', result
    assert result['pan_number'] == '••••234F', result
    assert result['mobile'] == '••••••3210', result
    assert '123456789012' not in json.dumps(result), result
    assert '9876543210' not in json.dumps(result), result
    docs = [d for d in result['documents'] if d['type'] == 'identityProof']
    assert docs and docs[0]['fileName'] == 'aadhaar.png', result
    state = api('state', new)
    kyc = [r for r in state['requests'] if r['kind'] == 'KYC'][0]
    assert kyc['government_id_number'] == '••••9012', kyc
    return kyc['id']

# Permissions: customers cannot view other customers; employee cannot view staff.
api('state?id=10002', c, code=403)
api('state?id=10004', e, code=403)
api('state?id=10003', a)
api('state', new)

# Unverified customer cannot deposit yet.
act(new, 'Deposit', amount=10, code=400)

# KYC approval credits the initial deposit.
act(a, 'Approve', kyc_request(100), detail='KYC')
# Deposit approval, transfer, insufficient funds, withdrawal approval.
act(e, 'Approve', request('Deposit', 500), detail='Deposit')
ref = str(uuid.uuid4())
act(new, 'Transfer', 10002, 100, ref=ref)
act(new, 'Transfer', 10002, 100, ref=ref)  # idempotent retry: must not double-pay
act(new, 'Transfer', 10002, 501, code=400)
act(e, 'Approve', request('Withdraw', 50), detail='Withdraw')
assert api('state', new)['balance'] == 450, api('state', new)['balance']

# Loan / credit card / debit card flows.
for kind in ['Loan', 'Credit card', 'Debit card']:
    rid = request(kind, 1000 if kind == 'Loan' else 0)
    act(e, 'Approve', rid, detail=kind)          # employee approves / recommends
    if kind != 'Debit card':
        act(a, 'Approve', rid, detail=kind)      # admin final approval
    act(new, 'Accept' if kind == 'Loan' else 'Activate', rid, detail=kind)
assert api('state', new)['balance'] == 1450, api('state', new)['balance']

print('NovaBank smoke checks passed')
