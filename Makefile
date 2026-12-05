.DEFAULT_GOAL := run
.NOTPARALLEL:
.PHONY: setup build test check run device-test live-test tools-test

setup build test check run device-test live-test:
	@bash scripts/android.sh $@

tools-test:
	@python3 -m unittest discover -s scripts -p 'test_*.py' -v
