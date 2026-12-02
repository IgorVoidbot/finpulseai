# Referência independente (Python decimal, precisão 34) para CompoundSimulatorTest. Rode: python3 compound_simulator_reference.py
from decimal import Decimal as D, getcontext, ROUND_HALF_EVEN
from datetime import date
getcontext().prec = 34
q = D('0.01')
def r2(x): return x.quantize(q, ROUND_HALF_EVEN)
def root(x, n): return x ** (D(1) / D(n))
def add_months(d, m):
    y, mo = divmod(d.month - 1 + m, 12)
    import calendar
    y += d.year; mo += 1
    return date(y, mo, min(d.day, calendar.monthrange(y, mo)[1]))
def ir(days):
    return D('0.225') if days <= 180 else D('0.20') if days <= 360 else D('0.175') if days <= 720 else D('0.15')

start = date(2026, 3, 10); c = D('100.00')
cdi = D('0.14899981'); pct = D('1.00'); selic = D('0.15'); pi = D('0.04')
cdi_d = root(1 + cdi, 252) - 1
fi_m = (1 + cdi_d * pct) ** 21 - 1
sav_m = D('0.005') if selic > D('0.085') else root(1 + D('0.70') * selic, 12) - 1
infl_m = root(1 + pi, 12)
def fisher(real): return (1 + real) * (1 + pi) - 1
def ann_due(rate_m, n): return c * sum((1 + rate_m) ** k for k in range(1, n + 1))
print('fi_m', fi_m)
for n in (12, 36, 60):
    red = add_months(start, n)
    gross = D(0); tax = D(0)
    for i in range(n):
        lot = add_months(start, i)
        v = c * (1 + fi_m) ** (n - i)
        gross += v; tax += (v - c) * ir((red - lot).days)
    g, t = r2(gross), r2(tax)
    defl = infl_m ** n
    print(n, 'invested', r2(c*n), 'checkReal', r2(c*n/defl),
          'sav', r2(ann_due(sav_m, n)), 'fi gross', g, 'tax', t, 'net', g - t, 'netReal', r2((g - t) / defl),
          'pess', r2(ann_due(root(1+fisher(D('0.00')),12)-1, n)),
          'base', r2(ann_due(root(1+fisher(D('0.04')),12)-1, n)), 'baseReal', r2(ann_due(root(1+fisher(D('0.04')),12)-1, n)/defl),
          'opt', r2(ann_due(root(1+fisher(D('0.08')),12)-1, n)))
# poupança na regra dos 70%
for s in ('0.085', '0.0851'):
    s = D(s)
    m = D('0.005') if s > D('0.085') else root(1 + D('0.70') * s, 12) - 1
    print('savings monthly selic', s, m.quantize(D('0.0000000001'), ROUND_HALF_EVEN))
