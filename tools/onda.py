#!/usr/bin/env python3
"""Scrive res/drawable/wave_*.xml: le colline dell'onda nel widget.

Ogni collina nasce piatta a sinistra, scorre a velocità costante verso il pallino, è più alta a metà strada e si
abbassa arrivando. Un animated-vector non sa ripetere una sequenza di disegni, ma ripete senza fine i numeri di un
gruppo: qui posizione e misura. Ogni collina ha una gemella mezzo giro dopo, quindi il disegno si ripete ogni 1,35 s.
Il salto da destra a sinistra avviene quando la collina è piatta e non si vede.
"""
import math, os

LAP = 2700          # durata del viaggio di una collina, in millisecondi
STEPS = 30          # punti con cui si descrive come cresce e si abbassa
TOP = 18.5          # altezza della collina più alta, su 24
WIDE = 38           # metà larghezza a metà strada, su 100
# Colore (file) -> colline: altezza, anticipo sul viaggio (0-1), opacità.
LAYERS = {
    "accent": [(1.0, 0, 1), (.58, .33, .7)],
    "second": [(.70, .83, .95), (.38, .22, .55)],
    "light": [(.70, .14, .92), (.34, .30, .55)],
}
HILL = "M-50,24C-32,24 -20,0 0,0C20,0 32,24 50,24z"


def size(x):
    s = math.sin(math.pi * x)
    return max(.001, s ** 1.1), max(.001, s ** 1.9)


def frames(name, points):
    keys = "\n".join(f'                    <keyframe android:fraction="{f:.4f}" android:value="{v:.3f}" />' for f, v in points)
    return (f'                <propertyValuesHolder android:propertyName="{name}" android:valueType="floatType">\n'
            f'{keys}\n                </propertyValuesHolder>')


def journey(start):
    """(istante, posizione) lungo un giro, con il salto a destra -> sinistra se cade dentro il giro."""
    at = {i / STEPS for i in range(STEPS + 1)}
    jump = (1 - start) % 1
    if jump == 0:
        return sorted((t, t) for t in at)
    out = [(t, (t + start) % 1) for t in at if abs(t - jump) > .012]
    return sorted(out + [(jump, 1.0), (jump + .0005, 0.0)])


def layer(hills):
    paths, targets = [], []
    for i, (height, start, alpha) in enumerate(hills):
        for j in (0, 1):
            name, way = f"h{i}{j}", journey((start + j / 2) % 1)
            sx = [(t, WIDE / 50 * size(x)[0]) for t, x in way]
            sy = [(t, TOP / 24 * height * size(x)[1]) for t, x in way]
            tx = [(t, 100 * x) for t, x in way if t in (0, 1) or x in (0, 1)]
            paths.append(f'''            <group android:name="{name}" android:pivotY="24" android:translateX="{tx[0][1]:.3f}" android:scaleX="{sx[0][1]:.3f}" android:scaleY="{sy[0][1]:.3f}">
                <path android:fillColor="#FFFFFFFF" android:fillAlpha="{alpha}" android:pathData="{HILL}" />
            </group>''')
            body = "\n".join([frames("translateX", tx), frames("scaleX", sx), frames("scaleY", sy)])
            targets.append(f'''    <target android:name="{name}">
        <aapt:attr name="android:animation">
            <objectAnimator android:duration="{LAP}" android:repeatCount="infinite" android:repeatMode="restart"
                android:interpolator="@android:interpolator/linear">
{body}
            </objectAnimator>
        </aapt:attr>
    </target>''')
    return '''<!-- Scritto da tools/onda.py: non modificare a mano. -->
<animated-vector xmlns:android="http://schemas.android.com/apk/res/android" xmlns:aapt="http://schemas.android.com/aapt">
    <aapt:attr name="android:drawable">
        <vector android:width="100dp" android:height="24dp" android:viewportWidth="100" android:viewportHeight="24">
''' + "\n".join(paths) + '''
        </vector>
    </aapt:attr>
''' + "\n".join(targets) + "\n</animated-vector>\n"


if __name__ == "__main__":
    here = os.path.join(os.path.dirname(os.path.abspath(__file__)), "../app/src/main/res/drawable")
    for name, hills in LAYERS.items():
        with open(os.path.join(here, f"wave_{name}.xml"), "w") as f:
            f.write(layer(hills))
