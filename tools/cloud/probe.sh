cd /home/claude/ai-tablet; git add probe.py .github/workflows/probe.yml; git -c user.name=ArchieKUO -c user.email=nmymdf@users.noreply.github.com commit -qm "probe sources"; git push -q origin probe; sleep 25
for i in $(seq 20); do S=$(gh run list -R nmymdf/ai-tablet -b probe -L1 --json status,databaseId --jq '.[0]|"\(.status) \(.databaseId)"'); case "$S" in completed*) break;; esac; sleep 6; done
J=$(gh run view ${S##* } -R nmymdf/ai-tablet --json jobs --jq '.jobs[0].databaseId'); gh api repos/nmymdf/ai-tablet/actions/jobs/$J/logs | cut -c30- | sed -n '/=====/,/Post job/p' | cut -c1-900
