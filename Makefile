.DEFAULT_GOAL := run
.NOTPARALLEL:
.PHONY: plan setup build release test check run install device-test live-test tools-test

plan setup build release test check run install device-test live-test:
	@bash scripts/android.sh $@

tools-test:
	@python3 -m unittest discover -s scripts -p 'test_*.py' -v
