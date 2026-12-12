import cv2, numpy as np, sys
for k in 'ABCD':
    for a in '01':
        im = cv2.imread(f'/tmp/fin_{k}{a}.png')
        if im is None: print('manque', k, a); continue
        small = cv2.resize(im, (480, 270), interpolation=cv2.INTER_AREA)
        lum = cv2.cvtColor(small, cv2.COLOR_BGR2GRAY)
        _, m = cv2.threshold(lum, 185, 255, cv2.THRESH_TOZERO)
        bright = cv2.bitwise_and(small, small, mask=(m > 0).astype(np.uint8) * 255)
        g1 = cv2.GaussianBlur(bright, (0, 0), 4); g2 = cv2.GaussianBlur(bright, (0, 0), 14)
        glow = cv2.addWeighted(g1, 0.55, g2, 0.65, 0)
        glow = cv2.resize(glow, (1920, 1080), interpolation=cv2.INTER_LINEAR)
        out = cv2.add(im, glow)
        cv2.imwrite(f'/home/claude/grand-quiz-tv/app/src/main/assets/www/set/{k}{a}.webp', out, [cv2.IMWRITE_WEBP_QUALITY, 80])
        print(k, a, 'ok')
