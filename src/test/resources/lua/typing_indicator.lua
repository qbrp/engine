return {
    entry = function(head)
        return { text = "<gold>Typing speaker</gold>", head = head }
    end,
    numeric_entry = function(head)
        return { text = 123, head = head }
    end,
    entry_callback = function(head)
        return function()
            return { text = "<gold>Typing speaker</gold>", head = head }
        end
    end,
    invalid_callback = function()
        return { text = "Invalid head", head = {} }
    end,
    hide = function()
        return nil
    end,
    invalid_results = function(head, wrong_userdata)
        return {
            scalar = false,
            empty = {},
            boolean_text = { text = false, head = head },
            missing_text = { head = head },
            missing_head = { text = "Missing head" },
            invalid_head = { text = "Invalid head", head = {} },
            wrong_userdata = { text = "Wrong userdata", head = wrong_userdata },
        }
    end,
}
