#!/bin/bash
set -e
cd "$(dirname "$0")/.."
export JAVA_HOME=${JAVA_HOME:-$HOME/jdk}; export PATH=$JAVA_HOME/bin:$PATH
OUT=tests/out
rm -rf "$OUT" && mkdir -p "$OUT"
# pure-java sources only (no android.*)
SRC=$(ls src/kr/newniverse/sms/{InboxLogic,FeedFilter,SmsSafety,ApptParser,CalLogic,MmsPdu,MmsLogic,MsgMerge,CalDecide,Casual,DepositParser,BillParser,MoneyLogic,MsgCal,CalIds}.java)
javac -encoding UTF-8 -source 17 -target 17 -d "$OUT" $SRC tests/InboxLogicTest.java tests/FeedFilterTest.java tests/CalTest.java tests/MmsTest.java tests/CalV5Test.java tests/CalV6Test.java tests/CalV7Test.java tests/CalV8Test.java tests/CalV9Test.java tests/CalV12Test.java tests/CalV13Test.java tests/CalV16Test.java tests/CalV17Test.java tests/MmsSendTest.java tests/MoneyTest.java
python3 tests/check_bridge.py
python3 - <<'PY'
import subprocess,sys
ok=True
for c in ["kr.newniverse.sms.InboxLogicTest","kr.newniverse.sms.FeedFilterTest","kr.newniverse.sms.CalTest","kr.newniverse.sms.MmsTest","kr.newniverse.sms.CalV5Test","kr.newniverse.sms.CalV6Test","kr.newniverse.sms.CalV7Test","kr.newniverse.sms.CalV8Test","kr.newniverse.sms.CalV9Test","kr.newniverse.sms.CalV12Test","kr.newniverse.sms.CalV13Test","kr.newniverse.sms.CalV16Test","kr.newniverse.sms.CalV17Test","kr.newniverse.sms.MmsSendTest","kr.newniverse.sms.MoneyTest"]:
    print("==",c)
    r=subprocess.run(["java","-cp","tests/out",c])
    if r.returncode!=0: ok=False
sys.exit(0 if ok else 1)
PY
