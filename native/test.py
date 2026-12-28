import json, subprocess, sys
pcm = sys.stdin.buffer.read()
for copies in (1, 11):
    payload = (pcm + bytes(32000))*copies + bytes(6*64000)
    out = subprocess.check_output(['build/native/host/test','build/model','build/vad'],input=payload)
    final, drafts = [], []
    quiet = 0
    heard = False
    for frame, line in enumerate(out.splitlines()):
        voice, batch = line.split(b' ',1)
        if voice == b'1':
            heard = True
            quiet = 0
        else: quiet += 1
        for e in json.loads(batch):
            if e['type']=='partial':
                draft=' '.join(w['text'] for w in e['open']+e['tail'])
                if draft: drafts.append((frame,draft))
            if e['type']=='commit':
                final.extend(w['text'] for w in e['words'])
        if quiet >= (125 if heard else 250): break
    print(copies, 'first draft',drafts[:1], 'updates',len(drafts),'stop', (frame+1)*.04,'final',' '.join(final)[:100])
    assert heard and quiet == 125 and len(drafts)>1
    assert drafts[0][0]*.04 < len(pcm)/64000
    assert 'italiano' in ' '.join(final).lower()
    if copies>1: assert drafts[-1][0]*.04 > 30
