# best/j.py (j0.py) + the stem + the end of the fire (a24) + small bursts in the wind + loose gas + the clock of the fire (a24)
cd "$(dirname "$0")"; python3 stem_part.py j0.py stem.py && python3 end_part.py stem.py mid.py && python3 wind_part.py mid.py wind0.py && python3 mix_part.py wind0.py wind.py && python3 loose_part.py wind.py loose.py && python3 clock_part.py loose.py j.py && python3 -m py_compile j.py && echo built
# and the whole life: the limit for every layer of wind + the late life (a24) = jl.py; the films to 150 s are of j.py
python3 limit_part.py j.py lim.py && python3 ../late/late_part.py lim.py jl.py && python3 -m py_compile jl.py && echo built jl
