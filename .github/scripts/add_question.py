"""Ajoute la question d'une proposition validée (issue GitHub) au fichier CSV de son thème."""
import json, os, re, sys, csv, io, unicodedata

FILES = {'Géographie': 'geographie.csv', 'Histoire': 'histoire.csv', 'Sport': 'sport.csv', 'Télévision': 'television.csv',
         'Cinéma': 'cinema.csv', 'Culture générale': 'culture_generale.csv', 'Autre': 'communaute.csv'}
HEAD = ['question', 'reponse_A', 'reponse_B', 'reponse_C', 'reponse_D', 'bonne (A-D)', 'difficulte (1-3)', 'temps (s)', 'theme']

def norm(s):
    s = unicodedata.normalize('NFD', s.lower()); s = ''.join(c for c in s if unicodedata.category(c) != 'Mn')
    return re.sub(r'[^a-z0-9]+', ' ', s).strip()

def fields(body):
    out, cur = {}, None
    for line in body.splitlines():
        m = re.match(r'^###\s+(.*)$', line)
        if m: cur = m.group(1).strip(); out[cur] = []; continue
        if cur is not None: out[cur].append(line)
    return {k: '\n'.join(v).strip().replace('_No response_', '').strip() for k, v in out.items()}

ev = json.load(open(os.environ['GITHUB_EVENT_PATH'], encoding='utf-8'))
f = fields(ev['issue']['body'] or '')
q = ' '.join(f.get('Question', '').split())
ans = [' '.join(f.get(f'Réponse {l}', '').split()) for l in 'ABCD']
good, theme = f.get('Bonne réponse', 'A'), f.get('Thème', 'Autre')
diff = {'Facile': 1, 'Moyenne': 2, 'Difficile': 3}.get(f.get('Difficulté', 'Facile'), 1)
out = open(os.environ['GITHUB_OUTPUT'], 'a', encoding='utf-8')
if not q or not all(ans) or good not in 'ABCD' or len(set(map(norm, ans))) < 4:
    out.write('result=invalid\n'); sys.exit(0)
path = os.path.join('questions', FILES.get(theme, 'communaute.csv'))
rows = []
if os.path.exists(path):
    rows = list(csv.reader(io.StringIO(open(path, encoding='utf-8-sig').read()), delimiter=';'))[1:]
for folder_file in os.listdir('questions'):
    if folder_file.endswith('.csv'):
        for r in csv.reader(io.StringIO(open(os.path.join('questions', folder_file), encoding='utf-8-sig').read()), delimiter=';'):
            if r and norm(r[0]) == norm(q): out.write('result=duplicate\n'); sys.exit(0)
rows.append([q, *ans, good, str(diff), '20' if diff == 3 else '15', theme if theme != 'Autre' else 'Questions de la communauté'])
buf = io.StringIO(); w = csv.writer(buf, delimiter=';', lineterminator='\r\n'); w.writerow(HEAD); w.writerows(rows)
open(path, 'w', encoding='utf-8-sig', newline='').write(buf.getvalue())
out.write(f'result=added\nfile={path}\n')
