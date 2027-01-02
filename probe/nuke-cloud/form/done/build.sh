cd "$(dirname "$0")"; python3 mk.py && python3 fire_part.py && python3 stem_part.py && python3 -m py_compile j.py && echo built
