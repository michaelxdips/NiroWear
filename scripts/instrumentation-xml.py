"""Convert literal AndroidJUnitRunner status records to JUnit XML; never infer success."""
import re
import sys
import xml.etree.ElementTree as E
from pathlib import Path

argv = sys.argv[1:]
expected = None
if "--smoke-classes" in argv:
    index = argv.index("--smoke-classes")
    expected = [name for name in argv[index + 1].split(",") if name]
    del argv[index:index + 2]
path = Path(argv[0])
raw = path.read_bytes()
text = raw.decode("utf-16" if raw.startswith((b"\xff\xfe", b"\xfe\xff")) else "utf-8-sig")
cases = []
runner_errors = []
state = {}
for line in text.splitlines():
    match = re.match(r"INSTRUMENTATION_STATUS: (class|test|stack)=(.*)", line)
    if match:
        state[match[1]] = match[2]
    match = re.match(r"INSTRUMENTATION_STATUS_CODE: (-?\d+)", line)
    if match:
        # Every status code closes a bundle. A diagnostic sendStatus(0) carries neither class nor
        # test, so it must never inherit the previous bundle's identity and become a fake result.
        code = int(match[1])
        if code <= 0 and "class" in state and "test" in state:
            cases.append((state.copy(), code))
        elif code in (-1, -2):
            runner_errors.append((code, state.get("stack", "See complete literal instrumentation log")))
        state = {}
if expected is None:
    assert cases or runner_errors, "No terminal test records"
suite = E.Element("testsuite", tests=str(len(cases) + len(runner_errors)),
                  failures=str(sum(code in (-1, -2) for _, code in cases)),
                  errors=str(len(runner_errors)), skipped=str(sum(code in (-3, -4) for _, code in cases)))
for case, code in cases:
    node = E.SubElement(suite, "testcase", classname=case.get("class", ""), name=case["test"])
    if code in (-1, -2):
        E.SubElement(node, "failure").text = case.get("stack", "See complete literal instrumentation log")
    elif code in (-3, -4):
        E.SubElement(node, "skipped").text = case.get("stack", "Skipped by runner")
for index, (code, stack) in enumerate(runner_errors, 1):
    node = E.SubElement(suite, "testcase", classname="AndroidJUnitRunner", name=f"runner-error-{index}")
    E.SubElement(node, "error", message=f"Unattributed instrumentation status {code}").text = stack
E.ElementTree(suite).write(path.with_suffix(".xml"), encoding="utf-8", xml_declaration=True)
print(suite.attrib)

if expected is None:
    if int(suite.attrib["failures"]) > 0 or int(suite.attrib["errors"]) > 0 or not cases:
        print("FULL_SUITE_FAIL: %s" % suite.attrib)
        sys.exit(1)
    sys.exit(0)

# Opt-in gate: the XML is written first, then the run is judged against the classes the workflow meant
# to execute. Any gap — a class that never ran, a duplicated record, a non-pass code, a missing final
# INSTRUMENTATION_CODE: -1 or an OK(n) that disagrees with the records — is a failure, never a pass.
if expected is not None:
    problems = []
    ran = {case.get("class", "") for case, _ in cases}
    if not expected or ran != set(expected):
        problems.append("classes ran %s != expected %s" % (sorted(ran), sorted(set(expected))))
    pairs = [(case.get("class", ""), case["test"]) for case, _ in cases]
    if len(pairs) != len(set(pairs)):
        problems.append("duplicate (class,test) records present")
    lines = [line.rstrip() for line in text.splitlines()]
    failed = sorted({line for line in lines if line.startswith("INSTRUMENTATION_STATUS_CODE:")
                     and line not in ("INSTRUMENTATION_STATUS_CODE: 0", "INSTRUMENTATION_STATUS_CODE: 1")})
    if failed:
        problems.append("non-pass or malformed status codes: %s" % failed)
    codes = [line for line in lines if line.startswith("INSTRUMENTATION_CODE:")]
    totals = [re.fullmatch(r"OK \((\d+) tests?\)", line) for line in lines if line.startswith("OK (")]
    if codes != ["INSTRUMENTATION_CODE: -1"]:
        problems.append("expected one final INSTRUMENTATION_CODE: -1, got %s" % codes)
    if len(totals) != 1 or totals[0] is None:
        problems.append("expected one valid OK (n tests) summary")
    elif int(totals[0][1]) != len(cases):
        problems.append("OK (%s tests) != %d recorded tests" % (totals[0][1], len(cases)))
    for problem in problems:
        print("SMOKE_CLASSES_FAIL: " + problem)
    sys.exit(1 if problems else 0)
