cd "$(dirname "$0")"; python3 last_part.py stem-parent.py j.py && python3 view_part.py && python3 -m py_compile j.py && echo built
