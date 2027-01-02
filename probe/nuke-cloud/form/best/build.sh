cd "$(dirname "$0")"; python3 plus_part.py end.py fired.py && python3 cap_part.py fired.py && python3 -m py_compile j.py && echo built
