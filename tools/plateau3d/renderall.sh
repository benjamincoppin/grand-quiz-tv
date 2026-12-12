for sh in A C D B; do for a in 0 1; do
  f=/tmp/fin_${sh}${a}.png; [ -f $f ] && continue
  /tmp/bv/bin/python scene.py $sh $a 1920 48 $f /tmp/fin_$sh.json >/dev/null 2>&1
done; done; echo DONE > /tmp/fin_done
