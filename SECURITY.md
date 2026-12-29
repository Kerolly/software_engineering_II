# Security policy

## Report a security problem

**Do not open a public issue or pull request for it.** Send a private report: [Report a vulnerability](https://github.com/Kerolly/software_engineering_II/security/advisories/new) (you need a GitHub account).

Please include:

- where the problem is: the page, the endpoint or the file, and the commit you tested;
- the steps to reproduce it on a local instance;
- what an attacker could do with it.

Leave out real passwords, tokens and data of other people.

## What happens next

Kodeling is a student project, so there is no reward and nobody is on call. We aim to:

1. answer within 7 days;
2. tell you in the report whether we can reproduce it and how serious we think it is;
3. fix it on `main`, then describe it in the [security findings](docs/security/findings.md), with your name if you want it there.

Please keep the problem private until the fix is on `main`.

## What we support

Only the latest commit on `main`. There are no released versions.

## Rules for testing

- Test **only on your own local instance**: `just dev`, as described in the [README](README.md#quick-start). Use invented accounts and data.
- Do not test a hosted instance of Kodeling, the machine or account of somebody else, or the services we use (GitHub, Firebase, the hosting platforms).

Code that escapes from the grader's sandbox is one of the most useful things you can report. How the grader is protected: [docs/design/grader.md](docs/design/grader.md).
