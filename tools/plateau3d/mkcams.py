import json, sys
src = sys.argv[1] if len(sys.argv) > 1 else '/tmp/fin_{}.json'
C = {}
for k in 'ABCD':
    j = json.load(open(src.format(k)))
    C[k] = {x: j[x] for x in ('view', 'fpx', 'shift', 'host', 'slots', 'order', 'desk', 'riser', 'screen', 'check')}
open('/home/claude/grand-quiz-tv/app/src/main/assets/www/set/cams.js', 'w').write('window.CAMS=' + json.dumps(C, separators=(',', ':')) + ';\n')
print('ok')
