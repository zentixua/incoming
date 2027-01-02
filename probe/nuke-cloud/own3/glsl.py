"""The bodies of j.py's Warp kernels as GLSL 4.3: the formulas are read from j.py itself, so the two cannot drift apart. What is stored where is written by hand (own.py)."""
import ast, re, inspect
FN = dict(length='float', dot='float', sqrt='same', exp='same', pow='same', abs='same', floor='same', sin='same', cos='same', atan='same', min='first', max='first', clamp='first', lerp='first', smoothstep='last', normalize='same', log='same',
          vec2='vec2', vec3='vec3', vec4='vec4', quat_from_axis_angle='vec4', mul='vec4', float='float', int='int')
NAME = dict(lerp='mix', quat_from_axis_angle='qaxis', mul='qmul')
OWN = dict(tile='float', tilev='vec3', at4='vec3', air='vec3', outside='vec3', girth='float', capr='float', stir='vec3', main_air='vec3', at3='vec4', rim='float', torn='float', glow='vec3', tone='vec3', burn='float')
class T:
    def __init__(t, mod, consts): t.tree = {n.name: n for n in ast.parse(open(mod).read()).body if isinstance(n, ast.FunctionDef)}; t.k = consts; t.uni = {}; t.shape = {}
    def num(t, v):
        if isinstance(v, bool): return str(v).lower(), 'bool'
        if isinstance(v, int): return str(v), 'int'
        r = repr(float(v)); return (r if '.' in r or 'e' in r else r + '.'), 'float'
    def fn(t, name, arrays={}, skip=0, tail=None, stores={}, pre='', ret=None):
        """arrays: name -> (type, template with {0} the indices or {here}); stores: name -> template with {i}, {v}"""
        n = t.tree[name]; t.env = {}; t.decl = {}; t.arr = arrays; t.st = stores; t.structs = {}; args = []; t.ret = ret
        for a in n.args.args:
            an = ast.unparse(a.annotation)
            if an in ('S', 'Ed', 'Sk', 'Ft'): t.structs[a.arg] = an.lower()
            elif 'array' in an: pass
            else:
                ty = {'wp.vec3': 'vec3', 'float': 'float', 'int': 'int', 'L8': 'skip'}.get(an, 'skip')
                if ty != 'skip': t.env[a.arg] = (a.arg + '_a', ty); args.append(f"{ty} {a.arg}_a")
        for k, v in re.findall(r'(\w+):(\w+)', pre): t.env[k] = (k, v)
        body = n.body[1:] if isinstance(n.body[0], ast.Expr) and isinstance(n.body[0].value, ast.Constant) else n.body
        out = ''.join(t.s(b, 1) for b in body[skip:]); d = ''.join(f"    {ty} {v};\n" for v, ty in t.decl.items())
        return args, d + out
    def var(t, name, ty):
        v = f"{'gll' if name == 'gl' else name}_{ {'float':'f','int':'i','vec3':'v','vec4':'q','bool':'b'}[ty] }"; t.decl[v] = ty; t.env[name] = (v, ty); return v
    def s(t, n, d):
        I = '    ' * d
        if isinstance(n, ast.Assign):
            g = n.targets[0]
            if isinstance(g, ast.Subscript):
                a = ast.unparse(g.value); i = t.idx(g.slice); v, ty = t.e(n.value); return I + t.st[a].format(*i, v=v, i='ivec3(' + ', '.join(i) + ')') + '\n'
            v, ty = t.e(n.value); return f"{I}{t.var(g.id, ty)} = {v};\n"
        if isinstance(n, ast.AugAssign):
            v, ty = t.e(n.value); x, tx = t.env[n.target.id]; o = {ast.Add: '+', ast.Sub: '-', ast.Mult: '*', ast.Div: '/'}[type(n.op)]; assert not (tx == 'int' and ty == 'float'), ast.unparse(n); return f"{I}{x} {o}= {v};\n"
        if isinstance(n, ast.If):
            c, _ = t.e(n.test); keep = dict(t.env); a = ''.join(t.s(b, d + 1) for b in n.body); e1 = dict(t.env); t.env = dict(keep); b = ''.join(t.s(x, d + 1) for x in n.orelse)
            for k, v in e1.items():
                if k not in t.env: t.env[k] = v
            return f"{I}if ({c}) {{\n{a}{I}}}" + (f" else {{\n{b}{I}}}" if b else '') + '\n'
        if isinstance(n, ast.For):
            a = [t.e(x)[0] for x in n.iter.args]; lo, hi = ('0', a[0]) if len(a) == 1 else a; v = f"{n.target.id}_n{d}"; t.env[n.target.id] = (v, 'int'); return f"{I}for (int {v} = {lo}; {v} < {hi}; {v}++) {{\n" + ''.join(t.s(b, d + 1) for b in n.body) + I + '}\n'
        if isinstance(n, ast.Return): return I + ('return;' if n.value is None else f"return {t.e(n.value)[0]};") + '\n'
        if isinstance(n, ast.Continue): return I + 'continue;\n'
        if isinstance(n, ast.Break): return I + 'break;\n'
        raise Exception(ast.unparse(n))
    def idx(t, s): return [t.e(x)[0] for x in (s.elts if isinstance(s, ast.Tuple) else [s])]
    def e(t, n):
        if isinstance(n, ast.Constant): return t.num(n.value)
        if isinstance(n, ast.Name):
            if n.id in t.env: return t.env[n.id]
            return t.num(t.k[n.id])
        if isinstance(n, ast.Attribute):
            b = n.value.id; k = f"{t.structs[b]}_{n.attr}"; ty = 'vec4' if n.attr in ('w1', 'w2', 'lean') else 'vec3' if n.attr in ('of', 'o0', 'o1', 'vort', 'clean') else 'int' if n.attr == 'wind' else 'float'; t.uni[k] = ty; return k, ty
        if isinstance(n, ast.Subscript):
            a = ast.unparse(n.value); i = t.idx(n.slice)
            if a in t.arr:
                ty, tp = t.arr[a]; h = ', '.join(i); return tp.format(*i, i=f"ivec3({h})"), ty
            if isinstance(n.value, ast.Attribute) and n.value.attr == 'shape': return t.shape[a[:-6]][int(i[0])], 'int'
            v, ty = t.e(n.value); return f"{v}[{i[0]}]", 'float'
        if isinstance(n, ast.UnaryOp): v, ty = t.e(n.operand); return f"(-{v})", ty
        if isinstance(n, ast.BinOp):
            a, ta = t.e(n.left); b, tb = t.e(n.right); o = {ast.Add: '+', ast.Sub: '-', ast.Mult: '*', ast.Div: '/', ast.Mod: '%', ast.BitAnd: '&', ast.RShift: '>>'}[type(n.op)]
            ty = ta if ta.startswith('vec') else tb if tb.startswith('vec') else 'float' if 'float' in (ta, tb) else 'int'; return f"({a} {o} {b})", ty
        if isinstance(n, ast.Compare): a, _ = t.e(n.left); b, _ = t.e(n.comparators[0]); return f"({a} {({ast.Lt: '<', ast.Gt: '>', ast.LtE: '<=', ast.GtE: '>=', ast.Eq: '==', ast.NotEq: '!='})[type(n.ops[0])]} {b})", 'bool'
        if isinstance(n, ast.BoolOp): return '(' + (' && ' if isinstance(n.op, ast.And) else ' || ').join(t.e(v)[0] for v in n.values) + ')', 'bool'
        if isinstance(n, ast.IfExp): c, _ = t.e(n.test); a, ta = t.e(n.body); b, tb = t.e(n.orelse); return f"({c} ? {a} : {b})", 'float' if 'float' in (ta, tb) else ta
        if isinstance(n, ast.Call):
            f = ast.unparse(n.func)
            if f == 'form.sampv': return f"sampv({t.e(n.args[1])[0]})", 'vec3'
            if f in OWN:
                a = [x for x in n.args if not (isinstance(x, ast.Name) and (x.id in t.structs or x.id in t.arr or x.id in ('nz', 'n', 'tl', 'm', 'src', 'D', 'Dz', 'Dt') and x.id not in t.env)) and (not isinstance(x, ast.Attribute) or getattr(n.func, 'id', '') == 'torn')]
                if f == 'at4' and ast.unparse(n.args[0]).startswith('sk.'): f = 'at4f' if ast.unparse(n.args[0]) == 'sk.far' else 'at4k'
                return f"{f}({', '.join(t.e(x)[0] for x in a)})", OWN.get(f, 'vec3')
            f = f.replace('wp.', ''); a = [t.e(x) for x in n.args]; k = FN[f]; ty = {'same': a[0][1], 'first': a[0][1], 'last': a[-1][1]}.get(k, k)
            return f"{NAME.get(f, f)}({', '.join(x[0] for x in a)})", ty
        raise Exception(ast.unparse(n))
