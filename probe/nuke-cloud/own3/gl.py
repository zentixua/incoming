import moderngl
def ctx():
    for k in (dict(backend='egl', libgl='libGL.so.1', libegl='libEGL.so.1'), dict(backend='x11', libgl='libGL.so.1', libx11='libX11.so.6'), {}):
        try: return moderngl.create_standalone_context(require=430, **k)
        except Exception as x: print('no', k, x)
