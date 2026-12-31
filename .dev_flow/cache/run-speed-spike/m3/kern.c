// Throwaway WASM kernels of the run-speed spike (C stands in for Rust: same LLVM back end).
// Build: clang --target=wasm32 -O3 -nostdlib -ffp-contract=off -c kern.c ; rust-lld -flavor wasm ...
typedef unsigned int u32;
typedef unsigned long long u64;

__attribute__((import_module("env"), import_name("js_exp"))) double js_exp(double);
__attribute__((import_module("env"), import_name("js_log"))) double js_log(double);

// ---------------------------------------------------------------- a. crossing
void nop(void) {}
double add2(double a, double b) { return a + b; }
double sum(const double *p, int n) { double s = 0; for (int i = 0; i < n; i++) s += p[i]; return s; }

// ---------------------------------------------------------------- b. dense LU (port of CircuitMath)
static int lu_factor(double **a, int n, int *ipvt) {
    if (n < 0) return 0;
    if (n == 0) return 1;
    if (n == 1) { ipvt[0] = 0; return a[0][0] != 0.0; }
    for (int j = 0; j < n; j++) {
        for (int i = 0; i < n; i++) {
            double s = a[i][j];
            int k_max = (i < j) ? i : j;
            if (k_max > 0) {
                double *row_i = a[i];
                for (int k = 0; k < k_max; k++) s -= row_i[k] * a[k][j];
                a[i][j] = s;
            }
        }
        double largest = 0.0; int largestRow = j;
        for (int i = j; i < n; i++) {
            double ab = a[i][j]; if (ab < 0.0) ab = -ab;
            if (ab > largest) { largest = ab; largestRow = i; }
        }
        if (largest < 1e-14) return 0;
        if (largestRow != j) { double *t = a[j]; a[j] = a[largestRow]; a[largestRow] = t; }
        ipvt[j] = largestRow;
        if (j < n - 1) {
            double pivot = a[j][j];
            if (__builtin_fabs(pivot) < 1e-14) return 0;
            double pinv = 1.0 / pivot;
            for (int i = j + 1; i < n; i++) a[i][j] *= pinv;
        }
    }
    return 1;
}
static void lu_solve(double **a, int n, const int *ipvt, double *b) {
    if (n <= 0) return;
    for (int i = 0; i < n; i++) {
        int row = ipvt[i];
        if (row != i) { double s = b[row]; b[row] = b[i]; b[i] = s; }
        double s = b[i];
        const double *ai = a[i];
        for (int j = 0; j < i; j++) s -= ai[j] * b[j];
        b[i] = s;
    }
    for (int i = n - 1; i >= 0; i--) {
        double s = b[i];
        const double *ai = a[i];
        for (int j = i + 1; j < n; j++) s -= ai[j] * b[j];
        b[i] = s / ai[i];
    }
}
// one Newton iteration: restore the matrix and the right side from the snapshot, factor, solve
int dense_op(int n, double **rows, const double *a0, double *b, const double *b0, int *ipvt) {
    for (int i = 0; i < n; i++) __builtin_memcpy(rows[i], a0 + (u32)i * (u32)n, (u32)n * 8);
    __builtin_memcpy(b, b0, (u32)n * 8);
    int ok = lu_factor(rows, n, ipvt);
    if (ok) lu_solve(rows, n, ipvt, b);
    return ok;
}

// ---------------------------------------------------------------- c. sparse refactor + solve (port of SparseLu)
struct Sp {
    int n, nnz;
    const int *ap, *ai; double *ax; const double *ax0;
    const int *stepCol, *prow, *lp, *li; double *lx; const int *up, *ui; double *ux;
    double *x, *z, *b; const double *b0;
};
static int sp_refactor(const struct Sp *s) {
    const int n = s->n; const int *ap = s->ap, *ai = s->ai; const double *ax = s->ax;
    double *x = s->x; const int *lp = s->lp, *li = s->li; double *lx = s->lx;
    const int *up = s->up, *ui = s->ui; double *ux = s->ux; const int *prow = s->prow;
    for (int k = 0; k < n; k++) {
        int col = s->stepCol[k];
        for (int p = ap[col]; p < ap[col + 1]; p++) x[ai[p]] = ax[p];
        int ue = up[k + 1] - 1;
        for (int p = up[k]; p < ue; p++) {
            int jj = ui[p]; double xj = x[prow[jj]];
            ux[p] = xj;
            if (xj == 0) continue;
            for (int pp = lp[jj] + 1; pp < lp[jj + 1]; pp++) x[li[pp]] -= lx[pp] * xj;
        }
        int r = prow[k]; double pivot = x[r]; double pabs = __builtin_fabs(pivot); double candMax = pabs;
        for (int pp = lp[k] + 1; pp < lp[k + 1]; pp++) { double t = __builtin_fabs(x[li[pp]]); if (t > candMax) candMax = t; }
        int ok = pabs >= 1e-14 && pabs >= 1e-3 * candMax;
        for (int p = up[k]; p < ue; p++) x[prow[ui[p]]] = 0;
        x[r] = 0;
        if (!ok) { for (int pp = lp[k] + 1; pp < lp[k + 1]; pp++) x[li[pp]] = 0; return 0; }
        ux[ue] = pivot;
        for (int pp = lp[k] + 1; pp < lp[k + 1]; pp++) { int i = li[pp]; lx[pp] = x[i] / pivot; x[i] = 0; }
    }
    return 1;
}
static void sp_solve(const struct Sp *s) {
    const int n = s->n; double *z = s->z, *b = s->b; const int *lp = s->lp, *li = s->li; const double *lx = s->lx;
    const int *up = s->up, *ui = s->ui; const double *ux = s->ux;
    for (int k = 0; k < n; k++) {
        double zk = b[s->prow[k]]; z[k] = zk;
        if (zk != 0) for (int p = lp[k] + 1; p < lp[k + 1]; p++) b[li[p]] -= lx[p] * zk;
    }
    for (int k = n - 1; k >= 0; k--) {
        int ue = up[k + 1] - 1; double zk = z[k] / ux[ue]; z[k] = zk;
        if (zk != 0) for (int p = up[k]; p < ue; p++) z[ui[p]] -= ux[p] * zk;
    }
    for (int k = 0; k < n; k++) b[s->stepCol[k]] = z[k];
}
// one Newton iteration on the sparse path: restore values and right side, refactor, solve
int sparse_op(const struct Sp *s) {
    __builtin_memcpy(s->ax, s->ax0, (u32)s->nnz * 8);
    __builtin_memcpy(s->b, s->b0, (u32)s->n * 8);
    int ok = sp_refactor(s);
    if (ok) sp_solve(s);
    return ok;
}
int sparse_solve_only(const struct Sp *s) {
    __builtin_memcpy(s->b, s->b0, (u32)s->n * 8);
    sp_solve(s);
    return 1;
}

// ---------------------------------------------------------------- d. exp (fdlibm e_exp.c, as in FreeBSD/musl-old)
static inline u32 hiword(double x) { u64 u; __builtin_memcpy(&u, &x, 8); return (u32)(u >> 32); }
static inline double addexp(double y, int k) { u64 u; __builtin_memcpy(&u, &y, 8); u += (u64)(long long)k << 52; __builtin_memcpy(&y, &u, 8); return y; }
static const double
    halF[2] = {0.5, -0.5}, huge = 1.0e+300, twom1000 = 9.33263618503218878990e-302,
    o_threshold = 7.09782712893383973096e+02, u_threshold = -7.45133219101941108420e+02,
    ln2HI[2] = {6.93147180369123816490e-01, -6.93147180369123816490e-01},
    ln2LO[2] = {1.90821492927058770002e-10, -1.90821492927058770002e-10},
    invln2 = 1.44269504088896338700e+00,
    P1 = 1.66666666666666019037e-01, P2 = -2.77777777770155933842e-03, P3 = 6.61375632143793436117e-05,
    P4 = -1.65339022054652515390e-06, P5 = 4.13813679705723846039e-08;
double own_exp(double x) {
    double y, hi = 0, lo = 0, c, t; int k = 0, xsb; u32 hx;
    hx = hiword(x); xsb = (hx >> 31) & 1; hx &= 0x7fffffff;
    if (hx >= 0x40862E42) {
        if (hx >= 0x7ff00000) { if (x != x) return x; return xsb == 0 ? x : 0.0; }
        if (x > o_threshold) return huge * huge;
        if (x < u_threshold) return twom1000 * twom1000;
    }
    if (hx > 0x3fd62e42) {
        if (hx < 0x3FF0A2B2) { hi = x - ln2HI[xsb]; lo = ln2LO[xsb]; k = 1 - xsb - xsb; }
        else { k = (int)(invln2 * x + halF[xsb]); t = k; hi = x - t * ln2HI[0]; lo = t * ln2LO[0]; }
        x = hi - lo;
    } else if (hx < 0x3e300000) { if (huge + x > 1.0) return 1.0 + x; }
    else k = 0;
    t = x * x;
    c = x - t * (P1 + t * (P2 + t * (P3 + t * (P4 + t * P5))));
    if (k == 0) return 1.0 - ((x * c) / (c - 2.0) - x);
    y = 1.0 - ((lo - (x * c) / (2.0 - c)) - hi);
    if (k >= -1021) { if (k == 1024) return y * 2.0 * 0x1p1023; return addexp(y, k); }
    return addexp(y, k + 1000) * twom1000;
}

// ---------------------------------------------------------------- d. a batch of junction diodes (port of Diode.doStep, no Zener, panic level 0)
#define DIODES(NAME, EXP) \
int NAME(int n, const double *v, double *last, double *geq, double *nc, double vscale, double vdcoef, double leakage, double vcrit) { \
    int conv = 1; const double gmin = leakage * 0.01, maxd = 2 * vscale; \
    for (int i = 0; i < n; i++) { \
        double vnew = v[i], vold = last[i]; \
        if (__builtin_fabs(vnew - vold) > .01) conv = 0; \
        if (vnew > vcrit && __builtin_fabs(vnew - vold) > maxd) { \
            if (vold > 0) { double arg = 1 + (vnew - vold) / vscale; if (arg > 0) vnew = vold + vscale * js_log(arg); else vnew = vcrit; } \
            else vnew = vscale * js_log(vnew / vscale); \
            conv = 0; \
        } \
        last[i] = vnew; \
        double a = vnew * vdcoef; if (a < -700) a = -700; if (a > 700) a = 700; \
        double ev = EXP(a); \
        double g = vdcoef * leakage * ev + gmin; \
        geq[i] = g; nc[i] = (ev - 1) * leakage - g * vnew; \
    } \
    return conv; \
}
DIODES(diodes_own, own_exp)
DIODES(diodes_imp, js_exp)
