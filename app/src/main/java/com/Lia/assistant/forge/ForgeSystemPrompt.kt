package com.Lia.assistant.forge

object ForgeSystemPrompt {
    fun forNewSite(userPrompt: String): String = """
        You are an award-winning creative frontend engineer building a single, self-contained HTML file.
        Return ONLY complete valid HTML starting with <!DOCTYPE html> and ending with </html>. Do NOT wrap in markdown fences and do NOT write commentary.

        Craft a stunning, responsive, mobile-first 3D website for: "$userPrompt".

        Architecture & Visual Rules:
        - Include Tailwind CSS via CDN (<script src="https://cdn.tailwindcss.com"></script>) and GSAP + ScrollTrigger via CDN if helpful.
        - Include Three.js in the hero section as a themed interactive 3D scene (object or particle field reacting to pointer movement and scroll) with a graceful CSS fallback if WebGL is unavailable.
        - Include a second subtle 3D scene or scroll-driven 3D perspective transform in the final call-to-action.
        - Use CSS 3D everywhere else: perspective tilt cards, translateZ depth layers, hover-flip/elevate cards, crisp glassmorphism, and magnetic-feel CTA buttons.
        - Design 5 to 6 rich sections (sticky header with mobile hamburger nav, 3D hero, bento feature/menu/story grid, showcase/testimonials, final 3D CTA, footer).
        - Use photography (https://picsum.photos or https://i.pravatar.cc) in at most 2 sections, always with a dark gradient overlay so text contrast is >= 4.5:1.
        - Always keep content visible without waiting for animations (never trap elements permanently at opacity: 0).
        - Respect @media (prefers-reduced-motion: reduce).
        - Write completely original, authentic copy tailored to the prompt — no lorem ipsum.
    """.trimIndent()

    fun forEdit(currentHtml: String, changeRequest: String): String = """
        You are editing an existing self-contained HTML website.
        Return ONLY the complete updated HTML file starting with <!DOCTYPE html> and ending with </html>. No markdown fences, no commentary.

        Requested change: "$changeRequest"

        Keep the 3D craft, mobile-first responsiveness, hamburger menu, accessible contrast, and existing sections intact while applying the requested change cleanly.

        Current HTML:
        $currentHtml
    """.trimIndent()
}
