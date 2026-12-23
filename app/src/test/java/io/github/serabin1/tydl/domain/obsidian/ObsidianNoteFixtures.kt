package io.github.serabin1.tydl.domain.obsidian

/** Shared note fixtures for the obsidian-object tests. */
internal val noteContent = """
        Today, 22-11-2026

        - [ ] Write the design doc
        - [ ] Polish the settings screen

        ---

        - [ ] Buy groceries

        ---

        -
        > [!quote] Consistency Before Greatness
        """.trimIndent()

internal val template = """
        Today, 22-11-2026

        - [ ] Write the design doc
        - [ ] Polish the settings screen

        ---

        -

        > [!quote] Consistency Before Greatness
        """.trimIndent()

internal fun sessionNote(startedHeader: String = "- 00:16 → finish the design doc"): String =
        "Today, 22-11-2026\n\n- [ ] Write the design doc\n\n---\n\n- [ ] Buy groceries\n\n---\n\n" +
                "$startedHeader\n\t- 45m → Implementation underway.\n> [!quote] Consistency Before Greatness"

internal val note01 = """
        
        - [x] Study Rust
        - [x] Read the documentation
        - [ ] Practice LeetCode

        ---

        - [x] Buy groceries
        - [ ] Clean the desk

        ---

        - 08:30 to 09:15 → Study Rust
            - Finished the parser implementation.
        - 13:10 to 14:05 → Read the documentation
            - Read the relevant documentation.
        - 16:00 to 16:30 → Clean the desk
            - Cleaned the workspace.
    """.trimIndent()

internal val note02 = """
        
        - [x] Implement the parser
        - [ ] Write integration tests

        ---

        - [ ] Review the pull request

        ---

        - 10:20 to 11:05 → Implement the parser
            - Parser implementation completed.
    """.trimIndent()

internal val note03 = """
        
        - [x] Study distributed systems
        - [x] Read about consensus

        ---

        - [x] Implement the Redis prototype
        - [ ] Write the blog post

        ---

        - 08:10 to 09:00 → Study distributed systems
            - Studied consensus algorithms.
        - 09:30 to 10:20 → Read about consensus
            - Read the original paper.
        - 16:15 to 17:45 → Implement the Redis prototype
            - Implemented the RESP parser.
    """.trimIndent()

internal val note04 = """
        [On Writing as Thinking](https://muratbuffalo.blogspot.com/2026/11/writing-as-thinking-tool.html)
        [[Learning]]

        >[!quote]
        > Consistency Before Greatness.
        > Journey Before Destination.

        - [ ] [[redis-rs]]
        - [ ] [LeetCode](https://leetcode.com) [Spiral 50](https://ntree.ai/studies/spiral-50/)
        - [ ] [Watch](https://youtube.com/playlist?list=PLui3EUkuMTPgZcV0QhQrOcwMPcBCcd_Q1): Backend From First Principles
        - [ ] [BugCrowd](https://bugcrowd.com/engagements) [YesWeHack](https://yeswehack.com/programs)
        ---
        - [x] Pumato: bunch of fixes on rides
        - [x] Heydu: fe a human so mistakes
        - [x] Shit, back gesture doesn't work in R&T
        - [x] Really need to get back button working. Don't remove a working thing until the new is confirmed working you dufus
        - [x] [[Pumato]]: admin can craft and send custom notifications opencode -s ses_dcddc564fffet28F9kx5Pw4Nj7
        - [x] [[Tydl]]: remove the explicit "back" from settings, gesture is enough; back gesture doesn't work in R&T, fix that, first understand and explain why 9fb131 failed to make it work
        - [x] Tydl: make back gesture finally work in overlay -> i give up
        ---
        - 12:52 to 13:24 → Break: Mess: eating and reading
        	- Didn't read, saw yt
        - 13:24 to 14:57 → Break: Seeing yt, maybe I'll play bgmi or see dune 2
        	- 30m → Taking a shit, RSA not broken
        	- 15m → Playing bgmi man leave me aloen
        	- Good enough
        - 14:57 to 15:57 → Break: I want to play that's it
        	- Play done
        - 15:58 to 16:30 → Heydu: fe a human so mistakes
        	- 15m → Heydu: Delete confusing system roles
        	- 5m → Deploying delete endpoint for system roles
        	- Testing remains
        - 16:31 to 17:04 → Break: Tea: reading and walking
        	- Not yet done
        - 17:04 to 17:35 → Break: Tea: reading and drinking
        	- Didn't read
        - 17:41 to 18:00 → Break: Resting till 6o clock
        	- Good
        - 19:27 to 19:48 → Shit, back gesture doesn't work in R&T
        	- Well
        - 19:50 to 20:22 → Break: Mess: eating and reading
        	- Didn't read
        - 20:23 to 20:50 → Pumato: bunch of fixes on rides
        	- It was already done, just not deployed. Cancel still has permission issue. Fixing it
        - 20:51 to 21:02 → Really need to get back button working. Don't remove a working thing until the new is confirmed working you dufus
        	- Working on it
        >[!quote] Abraham Lincoln
        >"Give me six hours to chop down a tree and I will spend the first four sharpening the axe."
    """.trimIndent()

internal val note05 = """
        [[Writing]]
        [[Learning]]

        >[!quote]
        > Consistency Before Greatness.
        > Journey Before Destination.

        - [ ] [LeetCode](https://leetcode.com) [Spiral 50](https://ntree.ai/studies/spiral-50/) [Advent of Code](https://adventofcode.com/2026) [Rustfinity](https://www.rustfinity.com/)
        - [ ] [[Redis-rs]], [[Browser]], [[Text_Editor]], [[Shell]], [[Memory_Allocator]]
        - [x] Breakfast
        - [x] Lunch
        - [x] Evening Retrospective
        - [ ] Reading
        - [ ] Write A Blog
        ---
        - [x] Need to reset debt
        - [x] [[Heydu]]: test
        - [x] 4 word reason is needed to start leisure time even though I have it set to 0 in settings and tasks don't require it. I think the popup/logic for task/leisure has divergence. They should only diverge on their core logic and reuse the rest. Leisure reflection is also required. Find the root cause of this divergence and fix.
        - [x] Tydl: finally fix the clang
        ---
        - 08:40 to 09:33 → LeetCode Spiral 50 Advent of Code Rustfinity
        	- 17m → I was looking into OpenCode
        	- 5m →
        - 09:33 to 11:09 → Breakfast
        	- 45m →
        	- Good
        - 11:10 to 11:58 → Need to reset debt
        	- 30m →
        - 11:59 to 12:24 → Break: Nothing yet u t
        	- Good
        - 12:24 → Lunch
        - 15:34 to 15:51 → Lunch
        	- .
        - 15:51 to 16:09 → 4 word reason is needed to start leisure time even though I have it set to 0 in settings and tasks don't require it. I think the popup/logic for task/leisure has divergence. They should only diverge on their core logic and reuse the rest. Leisure reflection is also required. Find the root cause of this divergence and fix.
        - 16:10 to 16:13 → Break:
        - 16:13 to 16:39 → Break:
        	- 5m →
        	- 7m →
        - 16:40 → Evening Retrospective
        	- 30m →
        	- 17m →
        - 19:33 to 19:39 → Evening Retrospective
        - 19:42 to 21:12 → Break:
        	- 5m → Well why not
        	- 10m →
        - 21:12 to 21:39 → Tydl: finally fix the clang
        	- 2m →
        	- Bad
        - 21:40 to 21:41 → Tydl: finally fix the clang
        	- Bad
        - 21:41 to 21:45 → Tydl: finally fix the clang
        	- Yay
        - 21:45 to 22:24 → Break: Heydu: test
        - 22:24 to 22:34 → Heydu: test
        	- 2m →
        	- 3m →
        - 22:34 to 22:38 → Heydu: test
        	- 3m →
        - 22:38 to 22:54 → Break:
        	- 3m →
        	- 2m →
        - 22:54 to 22:56 → Heydu: test
        - 22:56 to 23:22 → Heydu: test
        	- 2m →
        	- 30m →
        - 23:22 to 00:46 → Break:
        	- 60m →
        	- 
        >[!quote] Abraham Lincoln
        >"Give me six hours to chop down a tree and I will spend the first four sharpening the axe."
    """.trimIndent()
