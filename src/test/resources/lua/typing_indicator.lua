return {
    entry = function(head)
        return { text = "<gold>Typing speaker</gold>", head = head }
    end,
    hide = function()
        return nil
    end,
    invalid_results = function(head, wrong_userdata)
        return {
            scalar = false,
            empty = {},
            numeric_text = { text = 123, head = head },
            missing_text = { head = head },
            missing_head = { text = "Missing head" },
            invalid_head = { text = "Invalid head", head = {} },
            wrong_userdata = { text = "Wrong userdata", head = wrong_userdata },
        }
    end,
}
