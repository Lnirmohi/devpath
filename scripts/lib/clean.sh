# Sourced by scripts that print text supplied by GitHub or git (branch names, PR titles, commit subjects).
#
# clean: keeps tab, newline and printable ASCII only, and cuts every line at 200 characters. That removes terminal
# escape sequences, other control characters, bidirectional and zero-width characters and any non-ASCII text, and it
# bounds how much attacker-chosen text can reach a terminal or an agent's context. Status output is ASCII by design.
clean() { LC_ALL=C tr -cd '\11\12\40-\176' | cut -c1-200; }
